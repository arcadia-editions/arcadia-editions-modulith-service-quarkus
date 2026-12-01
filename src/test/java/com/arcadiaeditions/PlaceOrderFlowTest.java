package com.arcadiaeditions;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import com.arcadiaeditions.catalog.inventory.domain.ReservationStatus;
import com.arcadiaeditions.catalog.inventory.domain.StockReleaseReason;
import com.arcadiaeditions.catalog.inventory.domain.events.StockReleased;
import com.arcadiaeditions.catalog.inventory.repository.jpa.InventoryPositionRepository;
import com.arcadiaeditions.catalog.inventory.repository.jpa.StockReservationRepository;
import com.arcadiaeditions.common.BaseQuarkusHttpTest;
import com.arcadiaeditions.fulfillment.shipping.FulfillmentRepository;
import com.arcadiaeditions.fulfillment.shipping.FulfillmentShippingService;
import com.arcadiaeditions.fulfillment.shipping.PaymentNotCapturedException;
import com.arcadiaeditions.fulfillment.shipping.domain.FulfillmentStatus;
import com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentCancelled;
import com.arcadiaeditions.notifications.consumer.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.domain.events.OrderCancelledNotificationSent;
import com.arcadiaeditions.notifications.consumer.domain.events.OrderConfirmationSent;
import com.arcadiaeditions.notifications.consumer.domain.events.StockUnavailableNotificationSent;
import com.arcadiaeditions.notifications.consumer.repository.jpa.NotificationRepository;
import com.arcadiaeditions.orders.checkout.adapters.web.OrdersCheckoutApiController;
import com.arcadiaeditions.orders.checkout.core.domain.OrderStatus;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.OrderRepository;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.PaymentRepository;
import com.arcadiaeditions.payments.processing.application.port.driven.provider.PaymentProvider;
import com.arcadiaeditions.payments.processing.domain.PaymentStatus;
import com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized;
import com.arcadiaeditions.payments.processing.domain.event.PaymentCaptureFailed;
import com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured;
import com.arcadiaeditions.payments.processing.domain.event.PaymentFailed;
import com.arcadiaeditions.payments.processing.domain.event.PaymentRetried;
import com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted;
import com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed;
import com.arcadiaeditions.payments.processing.domain.event.PaymentVoided;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.annotation.Priority;
import jakarta.decorator.Decorator;
import jakarta.decorator.Delegate;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

/**
 * PlaceOrderFlow (place-order-flow.zfl:336-345), ends covered: completed (OrderConfirmationSent, also after one
 * failed authorization and a retry), stockGone (StockUnavailableNotificationSent, SKU sold out) and orderCancelled
 * (OrderCancelledNotificationSent) by decline (PAYMENT_DECLINED), fulfillment failure (PAYMENT_VOIDED), void refused
 * (PAYMENT_VOID_FAILED), capture failure (PAYMENT_VOIDED) and retries exhausted (PAYMENT_RETRY_EXHAUSTED). POST start-checkout follows the in-process events (completed: OrderCreated,
 * PaymentAuthorized, OrderConfirmed, FulfillmentScheduled, PaymentCaptured) to the end event.
 * Listeners run asynchronously after commit (board T-05): repository state is read with Awaitility, each read in its
 * own transaction. Not transactional: every step commits.
 */
@QuarkusTest
@TestProfile(PlaceOrderFlowTest.ProbeProfile.class)
@TestHTTPEndpoint(OrdersCheckoutApiController.class)
class PlaceOrderFlowTest extends BaseQuarkusHttpTest {

    static final String PROBE_FLAG = "test.payment-provider-probe.enabled";

    /** Turns the payment provider probe on: only this class runs with it (other @QuarkusTest classes pass through). */
    public static class ProbeProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    PROBE_FLAG, "true",
                    "arcadia.payments.retry.first-backoff", "PT0.2S",
                    "arcadia.payments.retry.second-backoff", "PT0.2S");
        }
    }

    /**
     * Looks at the state while a processor call is in flight, keyed by orderId (a listener of another test may still
     * be running): the Payment status during authorize, and markReadyToShip during capture. Delegates unchanged.
     */
    @Decorator
    @Priority(1)
    static class PaymentProviderProbe implements PaymentProvider {

        static final Map<String, Optional<PaymentStatus>> statusDuringAuthorize = new ConcurrentHashMap<>();
        static final Map<String, Optional<Throwable>> markReadyToShipDuringCapture = new ConcurrentHashMap<>();

        @Inject
        @Delegate
        PaymentProvider delegate;

        // off unless ProbeProfile (PlaceOrderFlowTest only) turns it on
        @ConfigProperty(name = PROBE_FLAG, defaultValue = "false")
        boolean enabled;

        @Inject
        PaymentRepository paymentRepository;

        @Inject
        FulfillmentRepository fulfillmentRepository;

        @Inject
        FulfillmentShippingService fulfillmentShippingService;

        @Override
        public AuthorizationResult authorize(AuthorizationRequest request) {
            if (!enabled) {
                return delegate.authorize(request);
            }
            statusDuringAuthorize.put(
                    request.orderId(),
                    inNewTransaction(() -> paymentRepository.findByOrderId(request.orderId()).map(p -> p.getStatus())));
            return delegate.authorize(request);
        }

        @Override
        public CaptureResult capture(CaptureRequest request) {
            if (!enabled) {
                return delegate.capture(request);
            }
            // own thread, own transaction: a refusal does not mark the capture transaction rollback-only
            Optional<Throwable> outcome;
            try {
                CompletableFuture.runAsync(() -> {
                            var fulfillmentId = inNewTransaction(() -> fulfillmentRepository
                                    .findByOrderId(request.orderId())
                                    .orElseThrow()
                                    .getId());
                            fulfillmentShippingService.markReadyToShip(fulfillmentId);
                        })
                        .join();
                outcome = Optional.empty();
            } catch (CompletionException e) {
                outcome = Optional.of(e.getCause());
            }
            markReadyToShipDuringCapture.put(request.orderId(), outcome);
            return delegate.capture(request);
        }

        @Override
        public VoidResult voidAuthorization(VoidRequest request) {
            return delegate.voidAuthorization(request);
        }
    }

    /** Records events published in listener threads, keyed by orderId. */
    @ApplicationScoped
    static class EventsRecorder {
        static final Map<String, PaymentAuthorized> paymentAuthorized = new ConcurrentHashMap<>();
        static final Map<String, java.util.List<PaymentFailed>> paymentFailed = new ConcurrentHashMap<>();
        static final Map<String, java.util.List<PaymentRetried>> paymentRetried = new ConcurrentHashMap<>();
        static final Map<String, java.util.List<PaymentRetryExhausted>> paymentRetryExhausted =
                new ConcurrentHashMap<>();
        static final Map<String, PaymentCaptured> paymentCaptured = new ConcurrentHashMap<>();
        static final Map<String, OrderConfirmationSent> orderConfirmationSent = new ConcurrentHashMap<>();

        static final Map<String, StockUnavailableNotificationSent> stockUnavailableNotificationSent =
                new ConcurrentHashMap<>();

        static final Map<String, PaymentCaptureFailed> paymentCaptureFailed = new ConcurrentHashMap<>();
        static final Map<String, PaymentVoided> paymentVoided = new ConcurrentHashMap<>();
        static final Map<String, PaymentVoidFailed> paymentVoidFailed = new ConcurrentHashMap<>();
        static final Map<String, FulfillmentCancelled> fulfillmentCancelled = new ConcurrentHashMap<>();
        static final Map<String, StockReleased> stockReleased = new ConcurrentHashMap<>();
        static final Map<String, OrderCancelledNotificationSent> orderCancelledNotificationSent =
                new ConcurrentHashMap<>();

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentFailed event) {
            paymentFailed
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentRetried event) {
            paymentRetried
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentRetryExhausted event) {
            paymentRetryExhausted
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentCaptureFailed event) {
            paymentCaptureFailed.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentVoided event) {
            paymentVoided.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentVoidFailed event) {
            paymentVoidFailed.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) FulfillmentCancelled event) {
            fulfillmentCancelled.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) StockReleased event) {
            stockReleased.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) OrderCancelledNotificationSent event) {
            orderCancelledNotificationSent.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) StockUnavailableNotificationSent event) {
            stockUnavailableNotificationSent.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentAuthorized event) {
            paymentAuthorized.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentCaptured event) {
            paymentCaptured.put(event.getOrderId(), event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) OrderConfirmationSent event) {
            orderConfirmationSent.put(event.getOrderId(), event);
        }
    }

    @TestHTTPResource
    URI endpoint;

    @Inject
    ObjectMapper objectMapper;

    @Inject
    OrderRepository orderRepository;

    @Inject
    StockReservationRepository stockReservationRepository;

    @Inject
    InventoryPositionRepository inventoryPositionRepository;

    @Inject
    PaymentRepository paymentRepository;

    @Inject
    FulfillmentRepository fulfillmentRepository;

    @Inject
    NotificationRepository notificationRepository;

    @Inject
    FulfillmentShippingService fulfillmentShippingService;

    @Test
    void completed_startCheckoutToOrderConfirmationSent() throws Exception {
        // data.sql SKU-001: plenty (avail 9); pm_ok, postal 28099 and example.com are non-trigger stand-in values
        var response = startCheckout(
                "CUS-FLOW-001", "flow.customer@example.com", "pm_ok", "SKU-001", 1, new BigDecimal("49.99"));
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();
        assertTrue(orderId.startsWith("ORD-"), orderId);

        // end completed: OrderConfirmationSent
        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderConfirmationSent.containsKey(orderId));
        var sent = EventsRecorder.orderConfirmationSent.get(orderId);
        assertEquals("flow.customer@example.com", sent.getRecipient());
        assertNotNull(sent.getSentAt());

        var capturedAt = new AtomicReference<java.time.Instant>();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CONFIRMED, order.getStatus());

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.CONFIRMED, reservations.get(0).getStatus());

            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.CAPTURED, payment.getStatus());
            assertEquals(1, payment.getAttemptCount());
            assertNotNull(payment.getAuthorizedAt());
            assertNotNull(payment.getCapturedAt());
            capturedAt.set(payment.getCapturedAt());

            var fulfillment = fulfillmentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(FulfillmentStatus.SCHEDULED, fulfillment.getStatus());
            // recordPaymentCaptured (place-order-flow.zfl:215-221)
            assertEquals(payment.getCapturedAt(), fulfillment.getPaymentCapturedAt());

            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CONFIRMATION)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            assertEquals(sent.getNotificationId(), notification.getNotificationId());
            return null;
        }));

        // the processor was called with the Payment already AUTHORIZATION_REQUESTED; it then ended AUTHORIZED
        assertEquals(
                Optional.of(PaymentStatus.AUTHORIZATION_REQUESTED),
                PaymentProviderProbe.statusDuringAuthorize.get(orderId));
        assertTrue(EventsRecorder.paymentAuthorized.containsKey(orderId), "PaymentAuthorized");
        assertTrue(EventsRecorder.paymentCaptured.containsKey(orderId), "PaymentCaptured");

        // before the capture was recorded, markReadyToShip was refused and named its cause
        var refusal = PaymentProviderProbe.markReadyToShipDuringCapture.get(orderId);
        assertNotNull(refusal, "markReadyToShip tried during capture");
        assertTrue(refusal.isPresent(), "markReadyToShip refused before capture");
        assertInstanceOf(PaymentNotCapturedException.class, refusal.get());
        assertTrue(refusal.get().getMessage().contains("payment not captured yet"), refusal.get().getMessage());

        // after it, markReadyToShip works
        var fulfillmentId = inNewTransaction(
                () -> fulfillmentRepository.findByOrderId(orderId).orElseThrow().getId());
        assertEquals(
                FulfillmentStatus.READY_TO_SHIP,
                fulfillmentShippingService.markReadyToShip(fulfillmentId).getStatus());
        assertEquals(
                FulfillmentStatus.READY_TO_SHIP,
                inNewTransaction(() -> fulfillmentRepository.findByOrderId(orderId).orElseThrow().getStatus()));
    }

    /** End stockGone (place-order-flow.zfl:340-345): data.sql SKU-004 has 0 available. */
    @Test
    void stockGone_startCheckoutWithSoldOutSku() throws Exception {
        var before = counters("SKU-004");

        var response = startCheckout(
                "CUS-FLOW-004", "flow.stockgone@example.com", "pm_ok", "SKU-004", 1, new BigDecimal("79.00"));
        assertEquals(409, response.statusCode(), response.body());
        assertTrue(
                response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"),
                response.headers().toString());
        var body = objectMapper.readTree(response.body());
        var orderId = body.path("orderId").asText();
        assertFalse(orderId.isBlank(), response.body());

        // end stockGone: StockUnavailableNotificationSent
        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.stockUnavailableNotificationSent.containsKey(orderId));
        var sent = EventsRecorder.stockUnavailableNotificationSent.get(orderId);
        assertEquals("flow.stockgone@example.com", sent.getRecipient());
        assertEquals(java.util.List.of("SKU-004"), sent.getSkus());
        assertNotNull(sent.getSentAt());

        inNewTransaction(() -> {
            assertTrue(orderRepository.findByOrderId(orderId).isEmpty(), "no Order stored");
            assertTrue(stockReservationRepository.findByOrderId(orderId).isEmpty(), "no reservation");
            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.STOCK_UNAVAILABLE)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            return null;
        });
        assertEquals(before, counters("SKU-004"));
    }

    /** End orderCancelled (place-order-flow.zfl:340-345) by decline: pm_decline makes the stand-in decline. */
    @Test
    void orderCancelled_startCheckoutWithDeclinedPayment() throws Exception {
        var before = counters("SKU-002");

        var response = startCheckout(
                "CUS-FLOW-002", "flow.declined@example.com", "pm_decline", "SKU-002", 1, new BigDecimal("29.99"));
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();
        assertTrue(orderId.startsWith("ORD-"), orderId);

        // end orderCancelled: OrderCancelledNotificationSent
        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
        var sent = EventsRecorder.orderCancelledNotificationSent.get(orderId);
        assertEquals("flow.declined@example.com", sent.getRecipient());
        assertEquals("PAYMENT_DECLINED", sent.getReason());
        assertNotNull(sent.getSentAt());

        var released = EventsRecorder.stockReleased.get(orderId);
        assertNotNull(released, "StockReleased");
        assertEquals(StockReleaseReason.PAYMENT_DECLINED, released.getReason());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.DECLINED, payment.getStatus());
            assertEquals("card_declined", payment.getFailureReason());
            assertEquals(1, payment.getAttemptCount(), "no retry after a decline");

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());

            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.getStatus());
            assertEquals("PAYMENT_DECLINED", order.getCancellationReason());

            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            return null;
        }));
        assertEquals(before, counters("SKU-002"));
    }

    /** End orderCancelled by fulfillment failure (place-order-flow.zfl:178-188, 236-266): postal 00000 fails carrier_unavailable. */
    @Test
    void orderCancelled_startCheckoutWithFulfillmentFailure() throws Exception {
        var before = counters("SKU-002");

        var response = startCheckout(
                "CUS-FLOW-007",
                "flow.fulfillmentfailed@example.com",
                "pm_ok",
                "SKU-002",
                1,
                new BigDecimal("29.99"),
                "00000");
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
        var sent = EventsRecorder.orderCancelledNotificationSent.get(orderId);
        assertEquals("flow.fulfillmentfailed@example.com", sent.getRecipient());
        assertEquals("PAYMENT_VOIDED", sent.getReason());
        assertNotNull(sent.getSentAt());

        var released = EventsRecorder.stockReleased.get(orderId);
        assertNotNull(released, "StockReleased");
        assertEquals(StockReleaseReason.PAYMENT_VOIDED, released.getReason());
        assertNull(EventsRecorder.fulfillmentCancelled.get(orderId), "no FulfillmentCancelled");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var fulfillment = fulfillmentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(FulfillmentStatus.FAILED, fulfillment.getStatus());
            assertEquals("carrier_unavailable", fulfillment.getFailureReason());
            // cancelFulfillment (OrderCancelled) stayed a no-op on a FAILED fulfillment
            assertNull(fulfillment.getCancelledAt());

            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.VOIDED, payment.getStatus());

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());

            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.getStatus());
            assertEquals("PAYMENT_VOIDED", order.getCancellationReason());

            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            return null;
        }));
        assertEquals(before, counters("SKU-002"));
    }

    /** End orderCancelled by void refused (place-order-flow.zfl:236-266, 322-334): pm_void_fail, postal 00000; the hold may still show. */
    @Test
    void orderCancelled_startCheckoutWithVoidRefused() throws Exception {
        var before = counters("SKU-005");

        var response = startCheckout(
                "CUS-FLOW-008",
                "flow.voidfailed@example.com",
                "pm_void_fail",
                "SKU-005",
                1,
                new BigDecimal("29.99"),
                "00000");
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
        assertNotNull(EventsRecorder.paymentVoidFailed.get(orderId), "PaymentVoidFailed");
        assertNull(EventsRecorder.paymentVoided.get(orderId));
        var sent = EventsRecorder.orderCancelledNotificationSent.get(orderId);
        assertEquals("flow.voidfailed@example.com", sent.getRecipient());
        assertEquals("PAYMENT_VOID_FAILED", sent.getReason());

        var released = EventsRecorder.stockReleased.get(orderId);
        assertNotNull(released, "StockReleased");
        assertEquals(StockReleaseReason.PAYMENT_VOID_FAILED, released.getReason());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var fulfillment = fulfillmentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(FulfillmentStatus.FAILED, fulfillment.getStatus());

            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.VOID_FAILED, payment.getStatus());

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());

            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.getStatus());
            assertEquals("PAYMENT_VOID_FAILED", order.getCancellationReason());

            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            assertTrue(notification.getBody().toLowerCase().contains("hold"), notification.getBody());
            return null;
        }));
        assertEquals(before, counters("SKU-005"));
    }

    /** End orderCancelled by capture failure (place-order-flow.zfl:190-200, 311-320): pm_capture_fail authorizes, then refuses the capture. */
    @Test
    void orderCancelled_startCheckoutWithCaptureFailure() throws Exception {
        var before = counters("SKU-002");

        var response = startCheckout(
                "CUS-FLOW-008", "flow.capturefailed@example.com", "pm_capture_fail", "SKU-002", 1, new BigDecimal("29.99"));
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
        var sent = EventsRecorder.orderCancelledNotificationSent.get(orderId);
        assertEquals("flow.capturefailed@example.com", sent.getRecipient());
        assertEquals("PAYMENT_VOIDED", sent.getReason());
        assertNotNull(sent.getSentAt());

        // sibling async listeners of OrderCancelled (void, cancel fulfillment, release stock) finish in any order
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertTrue(EventsRecorder.paymentCaptureFailed.containsKey(orderId), "PaymentCaptureFailed");
            assertTrue(EventsRecorder.paymentVoided.containsKey(orderId), "PaymentVoided");
            assertTrue(EventsRecorder.fulfillmentCancelled.containsKey(orderId), "FulfillmentCancelled");
            assertTrue(EventsRecorder.stockReleased.containsKey(orderId), "StockReleased");
        });
        assertEquals("capture_rejected", EventsRecorder.paymentCaptureFailed.get(orderId).getReason());
        var released = EventsRecorder.stockReleased.get(orderId);
        assertEquals(StockReleaseReason.PAYMENT_VOIDED, released.getReason());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.VOIDED, payment.getStatus());
            assertEquals("capture_rejected", payment.getFailureReason());
            assertNotNull(payment.getVoidedAt());

            var fulfillment = fulfillmentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(FulfillmentStatus.CANCELLED, fulfillment.getStatus());
            assertNotNull(fulfillment.getCancelledAt());
            assertEquals("PAYMENT_VOIDED", fulfillment.getCancellationReason());

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());

            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.getStatus());
            assertEquals("PAYMENT_VOIDED", order.getCancellationReason());

            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            return null;
        }));
        assertEquals(before, counters("SKU-002"));
        // the end is a cancellation: the order was never captured nor confirmed
        assertFalse(EventsRecorder.paymentCaptured.containsKey(orderId), "no PaymentCaptured");
        assertFalse(EventsRecorder.orderConfirmationSent.containsKey(orderId), "no OrderConfirmationSent");
    }

    /** Bounded retry (place-order-flow.zfl:124-146): pm_fail_once fails the first authorization, then authorizes. */
    @Test
    void retry_paymentFailedOnceThenCompleted() throws Exception {
        var response = startCheckout(
                "CUS-FLOW-005", "flow.retry@example.com", "pm_fail_once", "SKU-002", 1, new BigDecimal("29.99"));
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderConfirmationSent.containsKey(orderId));
        assertEquals(1, EventsRecorder.paymentFailed.getOrDefault(orderId, java.util.List.of()).size());
        assertEquals(1, EventsRecorder.paymentRetried.getOrDefault(orderId, java.util.List.of()).size());
        assertTrue(EventsRecorder.paymentAuthorized.containsKey(orderId), "PaymentAuthorized");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.CAPTURED, payment.getStatus());
            assertEquals(2, payment.getAttemptCount());
            assertEquals(
                    OrderStatus.CONFIRMED,
                    orderRepository.findByOrderId(orderId).orElseThrow().getStatus());
            return null;
        }));
        // still exactly one of each after the flow settled
        assertEquals(1, EventsRecorder.paymentFailed.get(orderId).size());
        assertEquals(1, EventsRecorder.paymentRetried.get(orderId).size());
        // attempt 2 saw AUTHORIZATION_REQUESTED already committed (a real transaction, read in a new one)
        assertEquals(
                Optional.of(PaymentStatus.AUTHORIZATION_REQUESTED),
                PaymentProviderProbe.statusDuringAuthorize.get(orderId));
    }

    /** End orderCancelled by retries exhausted (place-order-flow.zfl:124-136, 254-266): pm_fail_always, 3 attempts. */
    @Test
    void orderCancelled_startCheckoutWithRetriesExhausted() throws Exception {
        var before = counters("SKU-002");

        var response = startCheckout(
                "CUS-FLOW-006", "flow.exhausted@example.com", "pm_fail_always", "SKU-002", 1, new BigDecimal("29.99"));
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
        var sent = EventsRecorder.orderCancelledNotificationSent.get(orderId);
        assertEquals("flow.exhausted@example.com", sent.getRecipient());
        assertEquals("PAYMENT_RETRY_EXHAUSTED", sent.getReason());

        assertEquals(2, EventsRecorder.paymentRetried.getOrDefault(orderId, java.util.List.of()).size());
        assertNotNull(sent.getSentAt());
        var released = EventsRecorder.stockReleased.get(orderId);
        assertNotNull(released, "StockReleased");
        assertEquals(StockReleaseReason.PAYMENT_RETRY_EXHAUSTED, released.getReason());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.RETRY_EXHAUSTED, payment.getStatus());
            assertEquals(3, payment.getAttemptCount());

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());

            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.getStatus());
            assertEquals("PAYMENT_RETRY_EXHAUSTED", order.getCancellationReason());

            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                    .orElseThrow();
            assertEquals(NotificationStatus.SENT, notification.getStatus());
            assertNotNull(notification.getSentAt());
            return null;
        }));
        assertEquals(3, EventsRecorder.paymentFailed.get(orderId).size(), "PaymentFailed per attempt");
        assertEquals(1, EventsRecorder.paymentRetryExhausted.get(orderId).size(), "PaymentRetryExhausted");
        assertEquals(before, counters("SKU-002"));
    }

    record Counters(int available, int reserved, int sold) {}

    /** Inventory counters of a SKU, read in its own transaction. */
    Counters counters(String sku) {
        return inNewTransaction(() -> {
            var p = inventoryPositionRepository.findBySku(sku).orElseThrow();
            return new Counters(p.getAvailableQuantity(), p.getReservedQuantity(), p.getSoldQuantity());
        });
    }

    /** startCheckout with the default non-trigger postal code 28099. */
    HttpResponse<String> startCheckout(
            String customer, String email, String paymentMethod, String sku, int quantity, BigDecimal unitPrice)
            throws Exception {
        return startCheckout(customer, email, paymentMethod, sku, quantity, unitPrice, "28099");
    }

    /** POST /orders/start-checkout with one item and the given postal code; returns the response. */
    HttpResponse<String> startCheckout(
            String customer,
            String email,
            String paymentMethod,
            String sku,
            int quantity,
            BigDecimal unitPrice,
            String postalCode)
            throws Exception {
        var requestBody = """
            {
              "customerId": "%s",
              "customerEmail": "%s",
              "paymentMethodId": "%s",
              "currency": "EUR",
              "items": [ { "sku": "%s", "quantity": %d, "unitPrice": %s } ],
              "shippingAddress": {
                "name": "Flow Customer",
                "line1": "Calle Mayor 1",
                "line2": "2B",
                "city": "Madrid",
                "region": "Madrid",
                "postalCode": "%s",
                "country": "ES"
              }
            }
            """.formatted(customer, email, paymentMethod, sku, quantity, unitPrice.toPlainString(), postalCode);
        return httpClient.send(
                HttpRequest.newBuilder()
                        .uri(resourceUri(endpoint, "/orders/start-checkout"))
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    static <T> T inNewTransaction(Supplier<T> work) {
        return QuarkusTransaction.requiringNew().call(work::get);
    }
}
