package com.arcadiaeditions;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

import com.arcadiaeditions.catalog.inventory.domain.ReservationStatus;
import com.arcadiaeditions.catalog.inventory.domain.StockReleaseReason;
import com.arcadiaeditions.catalog.inventory.domain.StockReservation;
import com.arcadiaeditions.catalog.inventory.domain.events.StockReleased;
import com.arcadiaeditions.catalog.inventory.repository.jpa.InventoryPositionRepository;
import com.arcadiaeditions.catalog.inventory.repository.jpa.StockReservationRepository;
import com.arcadiaeditions.catalog.inventory.scheduling.ReservationExpiredScheduler;
import com.arcadiaeditions.common.BaseQuarkusHttpTest;
import com.arcadiaeditions.common.FlowProperties;
import com.arcadiaeditions.common.TestClock;
import com.arcadiaeditions.fulfillment.shipping.FulfillmentRepository;
import com.arcadiaeditions.fulfillment.shipping.FulfillmentShippingService;
import com.arcadiaeditions.fulfillment.shipping.PaymentNotCapturedException;
import com.arcadiaeditions.fulfillment.shipping.domain.FulfillmentStatus;
import com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentCancelled;
import com.arcadiaeditions.notifications.consumer.domain.NotificationStatus;
import com.arcadiaeditions.notifications.consumer.domain.NotificationType;
import com.arcadiaeditions.notifications.consumer.domain.events.NotificationDeliveryFailed;
import com.arcadiaeditions.notifications.consumer.domain.events.OrderCancelledNotificationSent;
import com.arcadiaeditions.notifications.consumer.domain.events.OrderConfirmationSent;
import com.arcadiaeditions.notifications.consumer.domain.events.StockUnavailableNotificationSent;
import com.arcadiaeditions.notifications.consumer.repository.jpa.NotificationRepository;
import com.arcadiaeditions.orders.checkout.adapters.web.OrdersCheckoutApiController;
import com.arcadiaeditions.orders.checkout.core.domain.OrderStatus;
import com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled;
import com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmationRejected;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.OrderRepository;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.PaymentRepository;
import com.arcadiaeditions.payments.processing.application.port.driven.provider.PaymentProvider;
import com.arcadiaeditions.payments.processing.application.port.driving.PaymentsProcessingService;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.AuthorizePaymentInput;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.CapturePaymentInput;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.GetPaymentStatusInput;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.GetPaymentStatusResult;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.ReauthorizePaymentInput;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.RetryPaymentInput;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.VoidPaymentInput;
import com.arcadiaeditions.payments.processing.domain.GetPaymentStatusOutcome;
import com.arcadiaeditions.payments.processing.domain.Payment;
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
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;

/**
 * PlaceOrderFlow (place-order-flow.zfl:336-345), ends covered: completed (OrderConfirmationSent, also after one
 * failed authorization and a retry), stockGone (StockUnavailableNotificationSent, SKU sold out) and orderCancelled
 * (OrderCancelledNotificationSent) by decline (PAYMENT_DECLINED), fulfillment failure (PAYMENT_VOIDED), void refused
 * (PAYMENT_VOID_FAILED), capture failure (PAYMENT_VOIDED), retries exhausted (PAYMENT_RETRY_EXHAUSTED) and reservation expired
 * (RESERVATION_EXPIRED: no payment, and a late authorization voided after it; a decline racing the timer releases once),
 * and notificationFailed (NotificationDeliveryFailed, mailbox_unavailable, when the cancellation notice cannot be
 * delivered). POST start-checkout follows the in-process events (completed: OrderCreated,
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

    /**
     * The CDI Clock of every @QuarkusTest: TestClock's fixed "now" (overrides its producer, @Priority 2). Under
     * ProbeProfile a test may move it forward ({@link #advanceTo}) and back ({@link #reset}), to bring the
     * ReservationExpired deadline of a new order into the past; elsewhere it never moves.
     */
    @ApplicationScoped
    @Alternative
    @Priority(2)
    static class ProbeClock extends Clock {

        private final AtomicReference<Instant> now = new AtomicReference<>(TestClock.NOW);

        @ConfigProperty(name = PROBE_FLAG, defaultValue = "false")
        boolean enabled;

        void advanceTo(Instant instant) {
            if (!enabled) {
                throw new IllegalStateException("ProbeClock moves only under ProbeProfile");
            }
            now.set(instant);
        }

        void reset() {
            now.set(TestClock.NOW);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant(), zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }

    /**
     * Controls the payments side of the reservation timer races, keyed by customerId (authorizePayment) or orderId
     * (getPaymentStatus); delegates unchanged otherwise, and always unless ProbeProfile.
     * <ul>
     *   <li>{@code dropAuthorization}: the OrderCreated delivery is lost, no Payment is ever created (no payment);
     *   <li>{@code holdAuthorization}: authorizePayment waits, before any Payment exists, until the test lets it go (a
     *       late OrderCreated delivery);
     *   <li>{@code afterNoPayment}: runs once right after getPaymentStatus answered NO_PAYMENT, inside the timer's
     *       expireReservation transaction (it has already read the order's RESERVED lines).
     * </ul>
     */
    @Decorator
    @Priority(1)
    static class PaymentsProcessingProbe implements PaymentsProcessingService {

        static final java.util.Set<String> dropAuthorization = ConcurrentHashMap.newKeySet();
        static final Map<String, CountDownLatch> holdAuthorization = new ConcurrentHashMap<>();
        static final Map<String, Runnable> afterNoPayment = new ConcurrentHashMap<>();

        @Inject
        @Delegate
        PaymentsProcessingService delegate;

        @ConfigProperty(name = PROBE_FLAG, defaultValue = "false")
        boolean enabled;

        @Override
        public Payment authorizePayment(AuthorizePaymentInput input) {
            if (enabled && dropAuthorization.contains(input.getCustomerId())) {
                return null;
            }
            var hold = enabled ? holdAuthorization.get(input.getCustomerId()) : null;
            if (hold != null) {
                try {
                    if (!hold.await(30, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("authorizePayment held too long: " + input.getOrderId());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }
            return delegate.authorizePayment(input);
        }

        @Override
        public GetPaymentStatusResult getPaymentStatus(GetPaymentStatusInput input) {
            var result = delegate.getPaymentStatus(input);
            if (enabled && result.getOutcome() == GetPaymentStatusOutcome.NO_PAYMENT) {
                var hook = afterNoPayment.remove(input.getOrderId());
                if (hook != null) {
                    hook.run();
                }
            }
            return result;
        }

        @Override
        public Payment reauthorizePayment(ReauthorizePaymentInput input) {
            return delegate.reauthorizePayment(input);
        }

        @Override
        public Payment retryPayment(RetryPaymentInput input) {
            return delegate.retryPayment(input);
        }

        @Override
        public Payment capturePayment(CapturePaymentInput input) {
            return delegate.capturePayment(input);
        }

        @Override
        public Payment voidPayment(VoidPaymentInput input) {
            return delegate.voidPayment(input);
        }
    }

    /**
     * Stages the reading of an order's reservation lines, keyed by orderId; delegates unchanged otherwise, and always
     * unless ProbeProfile. {@code staging}: the next read of the order's lines (findByOrderId or
     * findByOrderIdForUpdate) runs {@code beforeRead} before it reads (it may still wait on the lines' lock) and
     * {@code afterRead} with the statuses it read, before the reader goes on with them.
     */
    @Decorator
    @Priority(1)
    static class StockReservationRepositoryProbe implements StockReservationRepository {

        record Staging(Runnable beforeRead, java.util.function.Consumer<List<ReservationStatus>> afterRead) {}

        static final Map<String, Staging> staging = new ConcurrentHashMap<>();

        @Inject
        @Delegate
        StockReservationRepository delegate;

        @ConfigProperty(name = PROBE_FLAG, defaultValue = "false")
        boolean enabled;

        List<StockReservation> staged(String orderId, Supplier<List<StockReservation>> read) {
            var stage = enabled ? staging.remove(orderId) : null;
            if (stage == null) {
                return read.get();
            }
            stage.beforeRead().run();
            var result = read.get();
            stage.afterRead().accept(result.stream().map(StockReservation::getStatus).toList());
            return result;
        }

        @Override
        public List<StockReservation> findByOrderId(String orderId) {
            return staged(orderId, () -> delegate.findByOrderId(orderId));
        }

        @Override
        public List<StockReservation> findByOrderIdForUpdate(String orderId) {
            return staged(orderId, () -> delegate.findByOrderIdForUpdate(orderId));
        }

        @Override
        public StockReservation save(StockReservation entity) {
            return delegate.save(entity);
        }

        @Override
        public List<StockReservation> saveAll(List<StockReservation> entities) {
            return delegate.saveAll(entities);
        }

        @Override
        public StockReservation findById(Long id) {
            return delegate.findById(id);
        }

        @Override
        public void deleteById(Long id) {
            delegate.deleteById(id);
        }

        @Override
        public void delete(StockReservation entity) {
            delegate.delete(entity);
        }

        @Override
        public List<StockReservation> findAll() {
            return delegate.findAll();
        }

        @Override
        public List<StockReservation> findAll(int page, int size) {
            return delegate.findAll(page, size);
        }

        @Override
        public List<StockReservation> findByStatusAndExpiresAtLessThanEqual(
                ReservationStatus status, Instant expiresAt) {
            return delegate.findByStatusAndExpiresAtLessThanEqual(status, expiresAt);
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

        static final Map<String, java.util.List<NotificationDeliveryFailed>> notificationDeliveryFailed =
                new ConcurrentHashMap<>();

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) NotificationDeliveryFailed event) {
            notificationDeliveryFailed
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
        }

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

        static final Map<String, java.util.List<StockReleased>> stockReleasedAll = new ConcurrentHashMap<>();
        static final Map<String, java.util.List<OrderCancelled>> orderCancelled = new ConcurrentHashMap<>();
        static final Map<String, java.util.List<OrderConfirmationRejected>> orderConfirmationRejected =
                new ConcurrentHashMap<>();

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) StockReleased event) {
            stockReleased.put(event.getOrderId(), event);
            stockReleasedAll
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) OrderCancelled event) {
            orderCancelled
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) OrderConfirmationRejected event) {
            orderConfirmationRejected
                    .computeIfAbsent(event.getOrderId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                    .add(event);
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

    @Inject
    ReservationExpiredScheduler reservationExpiredScheduler;

    @Inject
    ProbeClock probeClock;

    @Inject
    FlowProperties flowProperties;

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
        var unavailableItems = body.path("unavailableItems");
        assertEquals(1, unavailableItems.size(), response.body());
        assertEquals("SKU-004", unavailableItems.get(0).path("sku").asText());
        assertEquals(1, unavailableItems.get(0).path("requestedQuantity").asInt());
        assertEquals(0, unavailableItems.get(0).path("availableQuantity").asInt());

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

    /** End notificationFailed (place-order-flow.zfl:336-345): declined order, @fail.invalid recipient, the stand-in sender fails. */
    @Test
    void notificationFailed_orderCancelledNotificationDeliveryFails() throws Exception {
        var before = counters("SKU-002");

        var response = startCheckout(
                "CUS-FLOW-015", "flow.nomail@fail.invalid", "pm_decline", "SKU-002", 1, new BigDecimal("29.99"));
        assertEquals(201, response.statusCode(), response.body());
        var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

        await().atMost(Duration.ofSeconds(30))
                .until(() -> EventsRecorder.notificationDeliveryFailed.containsKey(orderId));
        var failedAll = EventsRecorder.notificationDeliveryFailed.get(orderId);
        assertEquals(1, failedAll.size(), "one NotificationDeliveryFailed");
        var failed = failedAll.get(0);
        assertEquals(NotificationType.ORDER_CANCELLED, failed.getType());
        assertEquals("flow.nomail@fail.invalid", failed.getRecipient());
        assertEquals("mailbox_unavailable", failed.getReason());
        assertNotNull(failed.getFailedAt());
        assertFalse(EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
            var notification = notificationRepository
                    .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                    .orElseThrow();
            assertEquals(NotificationStatus.FAILED, notification.getStatus());
            assertNotNull(notification.getFailureReason());
            assertNotNull(notification.getFailedAt());

            var order = orderRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(OrderStatus.CANCELLED, order.getStatus());
            assertEquals("PAYMENT_DECLINED", order.getCancellationReason());

            var reservations = stockReservationRepository.findByOrderId(orderId);
            assertEquals(1, reservations.size());
            assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
            return null;
        }));
        assertEquals(before, counters("SKU-002"));
        assertFalse(EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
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
                "CUS-FLOW-012",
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
        var voidFailed = EventsRecorder.paymentVoidFailed.get(orderId);
        assertNotNull(voidFailed, "PaymentVoidFailed");
        assertEquals("carrier_unavailable", voidFailed.getReason());
        assertNotNull(voidFailed.getFailedAt());
        assertNull(EventsRecorder.fulfillmentCancelled.get(orderId), "no FulfillmentCancelled");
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
            assertEquals("carrier_unavailable", fulfillment.getFailureReason());
            // cancelFulfillment (OrderCancelled) stayed a no-op on a FAILED fulfillment
            assertNull(fulfillment.getCancelledAt());

            var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
            assertEquals(PaymentStatus.VOID_FAILED, payment.getStatus());
            assertEquals("carrier_unavailable", payment.getFailureReason());
            assertNotNull(payment.getVoidFailedAt());
            assertEquals(voidFailed.getFailedAt(), payment.getVoidFailedAt());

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

    /**
     * End orderCancelled by reservation expired (place-order-flow.zfl:268-309), no payment: the OrderCreated delivery
     * to payments is lost, the timer finds NO_PAYMENT and releases RESERVATION_EXPIRED. Fixture ORD-027 (no payment,
     * past its deadline at the fixed "now") ends the same way; ORD-028 (payment started) keeps its stock.
     */
    @Test
    void orderCancelled_reservationExpiredWithNoPayment() throws Exception {
        var before = counters("SKU-002");
        PaymentsProcessingProbe.dropAuthorization.add("CUS-FLOW-009");
        try {
            var response = startCheckout(
                    "CUS-FLOW-009", "flow.expired@example.com", "pm_ok", "SKU-002", 1, new BigDecimal("29.99"));
            assertEquals(201, response.statusCode(), response.body());
            var orderId = objectMapper.readTree(response.body()).path("orderId").asText();
            assertEquals(
                    new Counters(before.available() - 1, before.reserved() + 1, before.sold()), counters("SKU-002"));
            var expiresAt = expiresAt(orderId);
            assertEquals(TestClock.NOW.plus(flowProperties.reservation().window()), expiresAt);

            var fired = fireReservationExpired(orderId);
            assertTrue(fired.contains(orderId), fired.toString());

            await().atMost(Duration.ofSeconds(30))
                    .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
            var sent = EventsRecorder.orderCancelledNotificationSent.get(orderId);
            assertEquals("flow.expired@example.com", sent.getRecipient());
            assertEquals("RESERVATION_EXPIRED", sent.getReason());
            assertNotNull(sent.getSentAt());
            assertEquals(
                    StockReleaseReason.RESERVATION_EXPIRED, EventsRecorder.stockReleased.get(orderId).getReason());

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
                assertTrue(paymentRepository.findByOrderId(orderId).isEmpty(), "no Payment");

                var reservations = stockReservationRepository.findByOrderId(orderId);
                assertEquals(1, reservations.size());
                assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
                assertEquals(StockReleaseReason.RESERVATION_EXPIRED, reservations.get(0).getReleaseReason());
                assertEquals(expiresAt, reservations.get(0).getReleasedAt());

                var order = orderRepository.findByOrderId(orderId).orElseThrow();
                assertEquals(OrderStatus.CANCELLED, order.getStatus());
                assertEquals("RESERVATION_EXPIRED", order.getCancellationReason());

                var notification = notificationRepository
                        .findByOrderIdAndType(orderId, NotificationType.ORDER_CANCELLED)
                        .orElseThrow();
                assertEquals(NotificationStatus.SENT, notification.getStatus());
                return null;
            }));
            assertEquals(before, counters("SKU-002"));
            assertEquals(1, EventsRecorder.stockReleasedAll.get(orderId).size(), "one StockReleased");
            assertEquals(1, EventsRecorder.orderCancelled.get(orderId).size(), "one OrderCancelled");

            // fixtures: ORD-027 released by this run or an earlier one, ORD-028 left to payments
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
                var ord027 = stockReservationRepository.findByOrderId("ORD-027").get(0);
                assertEquals(ReservationStatus.RELEASED, ord027.getStatus());
                assertEquals(StockReleaseReason.RESERVATION_EXPIRED, ord027.getReleaseReason());
                var order027 = orderRepository.findByOrderId("ORD-027").orElseThrow();
                assertEquals(OrderStatus.CANCELLED, order027.getStatus());
                assertEquals("RESERVATION_EXPIRED", order027.getCancellationReason());
                assertEquals(
                        NotificationStatus.SENT,
                        notificationRepository
                                .findByOrderIdAndType("ORD-027", NotificationType.ORDER_CANCELLED)
                                .orElseThrow()
                                .getStatus());

                assertEquals(
                        ReservationStatus.RESERVED,
                        stockReservationRepository.findByOrderId("ORD-028").get(0).getStatus());
                assertEquals(
                        OrderStatus.CREATED,
                        orderRepository.findByOrderId("ORD-028").orElseThrow().getStatus());
                return null;
            }));
        } finally {
            PaymentsProcessingProbe.dropAuthorization.remove("CUS-FLOW-009");
        }
    }

    /**
     * Reservation expired, then a late authorization (place-order-flow.zfl:148-164, 236-309; fixture shape ORD-021):
     * OrderCreated reaches payments only after the timer released the stock and the order was cancelled. confirmOrder
     * rejects it (ORDER_CANCELLED), the authorization is voided, releaseStock (PaymentVoided) is a no-op: one
     * StockReleased, one OrderCancelled.
     */
    @Test
    void orderCancelled_reservationExpiredThenLateAuthorization() throws Exception {
        var before = counters("SKU-002");
        var hold = new CountDownLatch(1);
        PaymentsProcessingProbe.holdAuthorization.put("CUS-FLOW-010", hold);
        try {
            var response = startCheckout(
                    "CUS-FLOW-010", "flow.lateauth@example.com", "pm_ok", "SKU-002", 1, new BigDecimal("29.99"));
            assertEquals(201, response.statusCode(), response.body());
            var orderId = objectMapper.readTree(response.body()).path("orderId").asText();

            var fired = fireReservationExpired(orderId);
            assertTrue(fired.contains(orderId), fired.toString());
            await().atMost(Duration.ofSeconds(30))
                    .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(orderId));
            assertEquals(
                    "RESERVATION_EXPIRED",
                    EventsRecorder.orderCancelledNotificationSent.get(orderId).getReason());
            assertTrue(
                    inNewTransaction(() -> paymentRepository.findByOrderId(orderId).isEmpty()),
                    "no Payment while OrderCreated is held");

            // the late OrderCreated delivery: authorized by the stand-in (pm_ok)
            hold.countDown();
            await().atMost(Duration.ofSeconds(30))
                    .until(() -> EventsRecorder.paymentVoided.containsKey(orderId));
            assertTrue(EventsRecorder.paymentAuthorized.containsKey(orderId), "PaymentAuthorized");
            var rejected = EventsRecorder.orderConfirmationRejected.get(orderId);
            assertEquals(1, rejected.size(), "OrderConfirmationRejected");
            assertEquals("ORDER_CANCELLED", rejected.get(0).getReason());

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
                var payment = paymentRepository.findByOrderId(orderId).orElseThrow();
                assertEquals(PaymentStatus.VOIDED, payment.getStatus());
                assertNotNull(payment.getAuthorizedAt());
                assertNotNull(payment.getVoidedAt());

                var reservations = stockReservationRepository.findByOrderId(orderId);
                assertEquals(1, reservations.size());
                assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
                assertEquals(StockReleaseReason.RESERVATION_EXPIRED, reservations.get(0).getReleaseReason());

                var order = orderRepository.findByOrderId(orderId).orElseThrow();
                assertEquals(OrderStatus.CANCELLED, order.getStatus());
                assertEquals("RESERVATION_EXPIRED", order.getCancellationReason());
                return null;
            }));
            // releaseStock on PaymentVoided is a no-op: no second StockReleased, no second OrderCancelled
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> EventsRecorder
                                    .stockReleasedAll
                                    .get(orderId)
                                    .size()
                            == 1
                    && EventsRecorder.orderCancelled.get(orderId).size() == 1);
            assertEquals(before, counters("SKU-002"));
            assertFalse(EventsRecorder.paymentCaptured.containsKey(orderId), "no PaymentCaptured");
            assertFalse(EventsRecorder.orderConfirmationSent.containsKey(orderId), "no OrderConfirmationSent");
        } finally {
            hold.countDown();
            PaymentsProcessingProbe.holdAuthorization.remove("CUS-FLOW-010");
        }
    }

    /**
     * review-S3, restaged for the line locks (T-65): PaymentDeclined racing the reservation timer, the timer first.
     * The timer holds the order's lines (expireReservation) and got NO_PAYMENT; the held authorization is declined
     * and its releaseStock (PAYMENT_DECLINED) starts reading the lines while the timer still holds them. It waits for
     * the timer's commit and finds nothing RESERVED: a no-op. Released once (RESERVATION_EXPIRED), cancelled once.
     */
    @Test
    void race_paymentDeclinedWhileTimerExpires_releasesOnce() throws Exception {
        var before = counters("SKU-002");
        var hold = new CountDownLatch(1);
        PaymentsProcessingProbe.holdAuthorization.put("CUS-FLOW-011", hold);
        String orderId = null;
        try {
            var response = startCheckout(
                    "CUS-FLOW-011", "flow.race@example.com", "pm_decline", "SKU-002", 1, new BigDecimal("29.99"));
            assertEquals(201, response.statusCode(), response.body());
            orderId = objectMapper.readTree(response.body()).path("orderId").asText();
            var id = orderId;

            var declineReading = new CountDownLatch(1);
            var declineSaw = new AtomicReference<List<ReservationStatus>>();
            PaymentsProcessingProbe.afterNoPayment.put(orderId, () -> {
                // the timer holds the lines: the next read of them is the decline's releaseStock
                StockReservationRepositoryProbe.staging.put(
                        id, new StockReservationRepositoryProbe.Staging(declineReading::countDown, declineSaw::set));
                hold.countDown();
                awaitLatch(declineReading, "releaseStock reads the lines");
            });
            var fired = fireReservationExpired(orderId);
            assertTrue(fired.contains(orderId), fired.toString());
            assertFalse(PaymentsProcessingProbe.afterNoPayment.containsKey(orderId), "the timer saw NO_PAYMENT");

            await().atMost(Duration.ofSeconds(10)).until(() -> declineSaw.get() != null);
            assertEquals(List.of(ReservationStatus.RELEASED), declineSaw.get(), "releaseStock waited for the timer");
            await().atMost(Duration.ofSeconds(10))
                    .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(id));
            assertEquals(
                    "RESERVATION_EXPIRED",
                    EventsRecorder.orderCancelledNotificationSent.get(orderId).getReason());
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> EventsRecorder
                                    .stockReleasedAll
                                    .get(id)
                                    .size()
                            == 1
                    && EventsRecorder.orderCancelled.get(id).size() == 1);
            assertEquals(
                    StockReleaseReason.RESERVATION_EXPIRED,
                    EventsRecorder.stockReleasedAll.get(orderId).get(0).getReason());

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
                var payment = paymentRepository.findByOrderId(id).orElseThrow();
                assertEquals(PaymentStatus.DECLINED, payment.getStatus());

                var reservations = stockReservationRepository.findByOrderId(id);
                assertEquals(1, reservations.size());
                assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
                assertEquals(StockReleaseReason.RESERVATION_EXPIRED, reservations.get(0).getReleaseReason());

                var order = orderRepository.findByOrderId(id).orElseThrow();
                assertEquals(OrderStatus.CANCELLED, order.getStatus());
                assertEquals("RESERVATION_EXPIRED", order.getCancellationReason());
                return null;
            }));
            // released once: the counters are back exactly to where they were
            assertEquals(before, counters("SKU-002"));
        } finally {
            hold.countDown();
            PaymentsProcessingProbe.holdAuthorization.remove("CUS-FLOW-011");
            if (orderId != null) {
                PaymentsProcessingProbe.afterNoPayment.remove(orderId);
                StockReservationRepositoryProbe.staging.remove(orderId);
            }
        }
    }

    /**
     * PaymentDeclined racing the reservation timer, the decline first (T-65). releaseStock (PAYMENT_DECLINED) holds
     * the order's lines when the timer fires; expireReservation starts reading them, waits for the decline's commit
     * and finds nothing RESERVED: a no-op. Released once (PAYMENT_DECLINED), cancelled once.
     */
    @Test
    void race_paymentDeclinedBeforeTimerExpires_releasesOnce() throws Exception {
        var before = counters("SKU-002");
        var hold = new CountDownLatch(1);
        PaymentsProcessingProbe.holdAuthorization.put("CUS-FLOW-014", hold);
        String orderId = null;
        try {
            var response = startCheckout(
                    "CUS-FLOW-014", "flow.race.first@example.com", "pm_decline", "SKU-002", 1, new BigDecimal("29.99"));
            assertEquals(201, response.statusCode(), response.body());
            orderId = objectMapper.readTree(response.body()).path("orderId").asText();
            var id = orderId;
            var deadline = expiresAt(orderId);

            var declineHolding = new CountDownLatch(1);
            var timerReading = new CountDownLatch(1);
            var declineSaw = new AtomicReference<List<ReservationStatus>>();
            var timerSaw = new AtomicReference<List<ReservationStatus>>();
            StockReservationRepositoryProbe.staging.put(
                    orderId, new StockReservationRepositoryProbe.Staging(() -> {}, statuses -> {
                        // releaseStock holds the lines: the next read of them is the timer's
                        declineSaw.set(statuses);
                        StockReservationRepositoryProbe.staging.put(
                                id, new StockReservationRepositoryProbe.Staging(timerReading::countDown, timerSaw::set));
                        declineHolding.countDown();
                        awaitLatch(timerReading, "the timer reads the lines");
                    }));
            hold.countDown();
            awaitLatch(declineHolding, "releaseStock holds the lines");

            var fired = fireReservationExpired(orderId, deadline);
            assertTrue(fired.contains(orderId), fired.toString());
            assertEquals(List.of(ReservationStatus.RESERVED), declineSaw.get(), "releaseStock read first");
            assertEquals(List.of(ReservationStatus.RELEASED), timerSaw.get(), "the timer waited for releaseStock");

            await().atMost(Duration.ofSeconds(10))
                    .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(id));
            assertEquals(
                    "PAYMENT_DECLINED",
                    EventsRecorder.orderCancelledNotificationSent.get(orderId).getReason());
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> EventsRecorder
                                    .stockReleasedAll
                                    .get(id)
                                    .size()
                            == 1
                    && EventsRecorder.orderCancelled.get(id).size() == 1);
            assertEquals(
                    StockReleaseReason.PAYMENT_DECLINED,
                    EventsRecorder.stockReleasedAll.get(orderId).get(0).getReason());

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
                var payment = paymentRepository.findByOrderId(id).orElseThrow();
                assertEquals(PaymentStatus.DECLINED, payment.getStatus());

                var reservations = stockReservationRepository.findByOrderId(id);
                assertEquals(1, reservations.size());
                assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
                assertEquals(StockReleaseReason.PAYMENT_DECLINED, reservations.get(0).getReleaseReason());

                var order = orderRepository.findByOrderId(id).orElseThrow();
                assertEquals(OrderStatus.CANCELLED, order.getStatus());
                assertEquals("PAYMENT_DECLINED", order.getCancellationReason());
                return null;
            }));
            assertEquals(before, counters("SKU-002"));
        } finally {
            hold.countDown();
            PaymentsProcessingProbe.holdAuthorization.remove("CUS-FLOW-014");
            if (orderId != null) {
                StockReservationRepositoryProbe.staging.remove(orderId);
            }
        }
    }

    /**
     * review-S9 (T-65): a late PaymentAuthorized racing the reservation timer, the timer committing first
     * (place-order-flow.zfl:148-164, 236-245). The timer got NO_PAYMENT; before it releases, the held authorization
     * (pm_ok) is let go and confirmOrder reads the order's lines; the timer then commits its release. confirmOrder
     * must see the stock no longer held: OrderConfirmationRejected (STOCK_NOT_HELD) voids the authorization. The
     * stock is released once, the order cancelled once.
     */
    @Test
    void race_paymentAuthorizedWhileTimerExpires_voidsAuthorization() throws Exception {
        var before = counters("SKU-002");
        var hold = new CountDownLatch(1);
        PaymentsProcessingProbe.holdAuthorization.put("CUS-FLOW-013", hold);
        String orderId = null;
        try {
            var response = startCheckout(
                    "CUS-FLOW-013", "flow.race.auth@example.com", "pm_ok", "SKU-002", 1, new BigDecimal("29.99"));
            assertEquals(201, response.statusCode(), response.body());
            orderId = objectMapper.readTree(response.body()).path("orderId").asText();
            var id = orderId;

            var confirmReading = new CountDownLatch(1);
            var confirmSaw = new AtomicReference<List<ReservationStatus>>();
            PaymentsProcessingProbe.afterNoPayment.put(orderId, () -> {
                // the timer holds the lines: the next read of them is confirmOrder's. Whatever it read, it goes on
                // only after the timer's StockReleased (without the line lock it read RESERVED before that commit)
                StockReservationRepositoryProbe.staging.put(
                        id, new StockReservationRepositoryProbe.Staging(confirmReading::countDown, statuses -> {
                            confirmSaw.set(statuses);
                            await().atMost(Duration.ofSeconds(10))
                                    .until(() -> EventsRecorder.stockReleased.containsKey(id));
                        }));
                hold.countDown();
                awaitLatch(confirmReading, "confirmOrder reads the lines");
            });
            var fired = fireReservationExpired(orderId);
            assertTrue(fired.contains(orderId), fired.toString());
            assertFalse(PaymentsProcessingProbe.afterNoPayment.containsKey(orderId), "the timer saw NO_PAYMENT");

            await().atMost(Duration.ofSeconds(30))
                    .until(() -> EventsRecorder.orderCancelledNotificationSent.containsKey(id));
            assertEquals(
                    "RESERVATION_EXPIRED",
                    EventsRecorder.orderCancelledNotificationSent.get(orderId).getReason());
            await().atMost(Duration.ofSeconds(30)).until(() -> EventsRecorder.paymentVoided.containsKey(id));
            assertTrue(EventsRecorder.paymentAuthorized.containsKey(orderId), "PaymentAuthorized");
            var rejected = EventsRecorder.orderConfirmationRejected.get(orderId);
            assertEquals(1, rejected.size(), "OrderConfirmationRejected");
            assertEquals("STOCK_NOT_HELD", rejected.get(0).getReason());
            assertEquals(List.of(ReservationStatus.RELEASED), confirmSaw.get(), "confirmOrder waited for the timer");

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> inNewTransaction(() -> {
                var payment = paymentRepository.findByOrderId(id).orElseThrow();
                assertEquals(PaymentStatus.VOIDED, payment.getStatus());
                assertNotNull(payment.getAuthorizedAt());
                assertNotNull(payment.getVoidedAt());

                var reservations = stockReservationRepository.findByOrderId(id);
                assertEquals(1, reservations.size());
                assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
                assertEquals(StockReleaseReason.RESERVATION_EXPIRED, reservations.get(0).getReleaseReason());

                var order = orderRepository.findByOrderId(id).orElseThrow();
                assertEquals(OrderStatus.CANCELLED, order.getStatus());
                assertEquals("RESERVATION_EXPIRED", order.getCancellationReason());
                return null;
            }));
            // releaseStock on PaymentVoided is a no-op: one StockReleased, one OrderCancelled
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> EventsRecorder
                                    .stockReleasedAll
                                    .get(id)
                                    .size()
                            == 1
                    && EventsRecorder.orderCancelled.get(id).size() == 1);
            assertEquals(before, counters("SKU-002"));
            assertFalse(EventsRecorder.paymentCaptured.containsKey(orderId), "no PaymentCaptured");
            assertFalse(EventsRecorder.orderConfirmationSent.containsKey(orderId), "no OrderConfirmationSent");
        } finally {
            hold.countDown();
            PaymentsProcessingProbe.holdAuthorization.remove("CUS-FLOW-013");
            if (orderId != null) {
                PaymentsProcessingProbe.afterNoPayment.remove(orderId);
                StockReservationRepositoryProbe.staging.remove(orderId);
            }
        }
    }

    /** Deadline of the order's reservation, read in its own transaction. */
    Instant expiresAt(String orderId) {
        return inNewTransaction(
                () -> stockReservationRepository.findByOrderId(orderId).get(0).getExpiresAt());
    }

    /**
     * ReservationExpired (place-order-flow.zfl:268-278): the @Scheduled trigger is off in the test profile, so the job
     * runs here, with the Clock at the order's deadline (inclusive) and back to the fixed "now" after it.
     */
    List<String> fireReservationExpired(String orderId) {
        return fireReservationExpired(orderId, expiresAt(orderId));
    }

    /** ReservationExpired with the Clock at {@code deadline}, without reading the order's lines first. */
    List<String> fireReservationExpired(String orderId, Instant deadline) {
        probeClock.advanceTo(deadline);
        try {
            return reservationExpiredScheduler.expireDueReservations();
        } finally {
            probeClock.reset();
        }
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

    /** Waits for a staged step of a race; the bound only keeps a broken staging from hanging the test. */
    static void awaitLatch(CountDownLatch latch, String what) {
        try {
            assertTrue(latch.await(20, TimeUnit.SECONDS), what);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    static <T> T inNewTransaction(Supplier<T> work) {
        return QuarkusTransaction.requiringNew().call(work::get);
    }
}
