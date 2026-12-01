package com.arcadiaeditions.payments.processing.application.service;

import com.arcadiaeditions.payments.processing.adapter.driven.jpa.inmemory.*;
import com.arcadiaeditions.payments.processing.adapter.driven.provider.StandInPaymentProvider;
import com.arcadiaeditions.payments.processing.application.port.driven.provider.PaymentProvider;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.*;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.*;
import com.arcadiaeditions.payments.processing.application.service.mapper.*;
import com.arcadiaeditions.payments.processing.config.*;
import com.arcadiaeditions.payments.processing.domain.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for PaymentsProcessingService.
 */
public class PaymentsProcessingServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final PaymentsProcessingService paymentsProcessingService = context.paymentsProcessingService();

    final PaymentRepositoryInMemory paymentRepository = context.paymentRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    static AuthorizePaymentInput authorizeInput(String orderId, String paymentMethodId) {
        return new AuthorizePaymentInput()
                .setOrderId(orderId)
                .setCustomerId("CUST-100")
                .setCustomerEmail("customer100@example.com")
                .setAmount(new java.math.BigDecimal("59.90"))
                .setCurrency("EUR")
                .setPaymentMethodId(paymentMethodId);
    }

    @Test
    void authorizePaymentTest() {
        // OrderCreated for an order with no Payment yet, non-trigger payment method: authorized
        var payment = paymentsProcessingService.authorizePayment(authorizeInput("ORD-100", "pm_ok"));

        var saved = paymentRepository.findAll().stream()
                .filter(p -> "ORD-100".equals(p.getOrderId()))
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), payment);
        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.AUTHORIZED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, payment.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertEquals("STANDIN-ORD-100", payment.getProviderReference());
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-10-14T10:00:00Z"), payment.getAuthorizedAt());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-100", payment.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("customer100@example.com", payment.getCustomerEmail());
        org.junit.jupiter.api.Assertions.assertEquals("pm_ok", payment.getPaymentMethodId());
        org.junit.jupiter.api.Assertions.assertNull(payment.getFailureReason());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-100", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-100", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("59.90").compareTo(event.getAmount()));
        org.junit.jupiter.api.Assertions.assertEquals("EUR", event.getCurrency());
        org.junit.jupiter.api.Assertions.assertEquals("STANDIN-ORD-100", event.getProviderReference());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getAuthorizedAt());
    }

    @Test
    void authorizePaymentRedeliveryIsNoOpTest() {
        // ORD-002 (data/jpa/Payment/2.json): a Payment exists, AUTHORIZATION_REQUESTED a1 (a call in flight)
        var before = paymentRepository.findAll().stream()
                .filter(p -> "ORD-002".equals(p.getOrderId()))
                .findFirst()
                .orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.AUTHORIZATION_REQUESTED, before.getStatus());

        var payment = paymentsProcessingService.authorizePayment(authorizeInput("ORD-002", "pm_ok"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.AUTHORIZATION_REQUESTED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, payment.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertNull(payment.getProviderReference());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-002", payment.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(
                1,
                paymentRepository.findAll().stream()
                        .filter(p -> "ORD-002".equals(p.getOrderId()))
                        .count());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    /** The stand-in processor, with the authorization replaced. */
    static PaymentProvider processor(
            java.util.function.Function<PaymentProvider.AuthorizationRequest, PaymentProvider.AuthorizationResult>
                    authorize) {
        return new StandInPaymentProvider() {
            @Override
            public AuthorizationResult authorize(AuthorizationRequest request) {
                return authorize.apply(request);
            }
        };
    }

    @Test
    void authorizePaymentSavesRequestedBeforeCallingProcessorTest() {
        var seenStatus = new java.util.concurrent.atomic.AtomicReference<PaymentStatus>();
        var seenAttempt = new java.util.concurrent.atomic.AtomicReference<Integer>();
        var requestAttempt = new java.util.concurrent.atomic.AtomicReference<Integer>();
        var service = context.paymentsProcessingService(
                processor(request -> {
                    var stored = paymentRepository.findByOrderId(request.orderId()).orElseThrow();
                    seenStatus.set(stored.getStatus());
                    seenAttempt.set(stored.getAttemptCount());
                    requestAttempt.set(request.attempt());
                    return PaymentProvider.AuthorizationResult.authorized("STANDIN-" + request.orderId());
                }),
                com.arcadiaeditions.common.TestFlowProperties.defaults());

        var payment = service.authorizePayment(authorizeInput("ORD-101", "pm_ok"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.AUTHORIZATION_REQUESTED, seenStatus.get());
        org.junit.jupiter.api.Assertions.assertEquals(1, seenAttempt.get());
        org.junit.jupiter.api.Assertions.assertEquals(1, requestAttempt.get());
        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.AUTHORIZED, payment.getStatus());
    }

    @Test
    void authorizePaymentProcessorTimeoutEndsFailedTest() {
        var service = context.paymentsProcessingService(
                processor(request -> {
                    try {
                        Thread.sleep(5_000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return PaymentProvider.AuthorizationResult.authorized("STANDIN-" + request.orderId());
                }),
                com.arcadiaeditions.common.TestFlowProperties.withProcessorTimeout(Duration.ofMillis(100)));

        var payment = service.authorizePayment(authorizeInput("ORD-102", "pm_ok"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.FAILED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("processor_timeout", payment.getFailureReason());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), payment.getFailedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, payment.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertNull(payment.getProviderReference());
        org.junit.jupiter.api.Assertions.assertEquals(
                PaymentStatus.FAILED,
                paymentRepository.findByOrderId("ORD-102").orElseThrow().getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().stream()
                .noneMatch(e -> e instanceof com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized));

        assertSingleFailedEvent("ORD-102", "processor_timeout");
    }

    @Test
    void authorizePaymentProcessorThrowsEndsFailedTest() {
        var service = context.paymentsProcessingService(
                processor(request -> {
                    throw new IllegalStateException("processor down");
                }),
                com.arcadiaeditions.common.TestFlowProperties.defaults());

        var payment = service.authorizePayment(authorizeInput("ORD-103", "pm_ok"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.FAILED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("processor_error", payment.getFailureReason());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), payment.getFailedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                PaymentStatus.FAILED,
                paymentRepository.findByOrderId("ORD-103").orElseThrow().getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().stream()
                .noneMatch(e -> e instanceof com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized));

        assertSingleFailedEvent("ORD-103", "processor_error");
    }

    @Test
    void authorizePaymentProcessorUnavailableEndsFailedWithEventTest() {
        var service = context.paymentsProcessingService(
                processor(request -> PaymentProvider.AuthorizationResult.failed("processor_unavailable")),
                com.arcadiaeditions.common.TestFlowProperties.defaults());

        var payment = service.authorizePayment(authorizeInput("ORD-104", "pm_fail_always"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.FAILED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("processor_unavailable", payment.getFailureReason());
        assertSingleFailedEvent("ORD-104", "processor_unavailable");
    }

    private void assertSingleFailedEvent(String orderId, String reason) {
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.payments.processing.domain.event.PaymentFailed) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(orderId, event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-100", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertEquals(reason, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getFailedAt());
    }

    @Test
    void authorizePaymentDeclinedEndsDeclinedWithEventNoRetryTest() {
        var payment = paymentsProcessingService.authorizePayment(authorizeInput("ORD-101", "pm_decline"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.DECLINED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, payment.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), payment.getDeclinedAt());
        org.junit.jupiter.api.Assertions.assertEquals("card_declined", payment.getFailureReason());
        org.junit.jupiter.api.Assertions.assertNull(payment.getAuthorizedAt());
        org.junit.jupiter.api.Assertions.assertNull(payment.getFailedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                PaymentStatus.DECLINED,
                paymentRepository.findByOrderId("ORD-101").orElseThrow().getStatus());

        // exactly one event, PaymentDeclined; no PaymentFailed (no retry)
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-101", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-100", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("59.90").compareTo(event.getAmount()));
        org.junit.jupiter.api.Assertions.assertEquals("EUR", event.getCurrency());
        org.junit.jupiter.api.Assertions.assertEquals("card_declined", event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getDeclinedAt());
    }

    @Test
    void standInPaymentProviderTriggersTest() {
        var standIn = new StandInPaymentProvider();
        var amount = new java.math.BigDecimal("59.90");
        java.util.function.BiFunction<String, Integer, PaymentProvider.AuthorizationResult> authorize =
                (pm, attempt) -> standIn.authorize(
                        new PaymentProvider.AuthorizationRequest("ORD-100", pm, amount, "EUR", attempt));
        var ok = PaymentProvider.AuthorizationResult.authorized("STANDIN-ORD-100");
        var unavailable = PaymentProvider.AuthorizationResult.failed("processor_unavailable");

        org.junit.jupiter.api.Assertions.assertEquals(ok, authorize.apply("pm_ok", 1));
        org.junit.jupiter.api.Assertions.assertEquals(ok, authorize.apply("PM-001", 1));
        org.junit.jupiter.api.Assertions.assertEquals(PaymentProvider.AuthorizationResult.declined("card_declined"), authorize.apply("pm_decline", 1));
        org.junit.jupiter.api.Assertions.assertEquals(unavailable, authorize.apply("pm_fail_once", 1));
        org.junit.jupiter.api.Assertions.assertEquals(ok, authorize.apply("pm_fail_once", 2));
        for (int attempt = 1; attempt <= 3; attempt++) {
            org.junit.jupiter.api.Assertions.assertEquals(unavailable, authorize.apply("pm_fail_always", attempt));
        }
        org.junit.jupiter.api.Assertions.assertEquals(
                PaymentProvider.AuthorizationResult.authorized("STANDIN-CAPFAIL-ORD-100"),
                authorize.apply("pm_capture_fail", 1));
        org.junit.jupiter.api.Assertions.assertEquals(ok, authorize.apply("pm_void_fail", 1));

        org.junit.jupiter.api.Assertions.assertEquals(
                new PaymentProvider.CaptureResult(true, null),
                standIn.capture(new PaymentProvider.CaptureRequest("ORD-100", "pm_ok", "STANDIN-ORD-100", amount, "EUR")));
        org.junit.jupiter.api.Assertions.assertEquals(
                new PaymentProvider.CaptureResult(false, "capture_rejected"),
                standIn.capture(new PaymentProvider.CaptureRequest(
                        "ORD-100", "pm_capture_fail", "STANDIN-CAPFAIL-ORD-100", amount, "EUR")));
        org.junit.jupiter.api.Assertions.assertEquals(
                new PaymentProvider.VoidResult(true, null),
                standIn.voidAuthorization(
                        new PaymentProvider.VoidRequest("ORD-100", "pm_ok", "STANDIN-ORD-100", "FULFILLMENT_FAILED")));
        org.junit.jupiter.api.Assertions.assertEquals(
                new PaymentProvider.VoidResult(false, "void_rejected"),
                standIn.voidAuthorization(new PaymentProvider.VoidRequest(
                        "ORD-100", "pm_void_fail", "STANDIN-ORD-100", "FULFILLMENT_FAILED")));
    }

    @Test
    void reauthorizePaymentTest() { // TODO: implement this test
    }

    @Test
    void retryPaymentTest() {
        // ORD-008 (data/jpa/Payment/8.json): FAILED a1, below the limit: retried, stays FAILED, attemptCount untouched
        var payment = paymentsProcessingService.retryPayment(
                new RetryPaymentInput().setOrderId("ORD-008").setAttemptCount(1));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.FAILED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, payment.getAttemptCount());
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.payments.processing.domain.event.PaymentRetried) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-008", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-008", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getRetriedAt());
    }

    @Test
    void retryPaymentExhaustedTest() {
        // ORD-009 (data/jpa/Payment/9.json): FAILED a3, at the limit: RETRY_EXHAUSTED
        var payment = paymentsProcessingService.retryPayment(
                new RetryPaymentInput().setOrderId("ORD-009").setAttemptCount(3));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.RETRY_EXHAUSTED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(3, payment.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertEquals(
                PaymentStatus.RETRY_EXHAUSTED,
                paymentRepository.findByOrderId("ORD-009").orElseThrow().getStatus());
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-009", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-009", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(3, event.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertEquals("processor_unavailable", event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getExhaustedAt());
    }

    @Test
    void retryPaymentNoPaymentTest() {
        var payment = paymentsProcessingService.retryPayment(
                new RetryPaymentInput().setOrderId("ORD-404").setAttemptCount(1));

        org.junit.jupiter.api.Assertions.assertNull(payment);
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void retryPaymentRedeliveryIsNoOpTest() {
        // ORD-011: already RETRY_EXHAUSTED (redelivery); ORD-008 with a stale attempt count (a2 != a1)
        var exhausted = paymentsProcessingService.retryPayment(
                new RetryPaymentInput().setOrderId("ORD-011").setAttemptCount(3));
        var stale = paymentsProcessingService.retryPayment(
                new RetryPaymentInput().setOrderId("ORD-008").setAttemptCount(2));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.RETRY_EXHAUSTED, exhausted.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.FAILED, stale.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, stale.getAttemptCount());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    /** The stand-in processor, counting capture calls. */
    static PaymentProvider capturesCounted(java.util.concurrent.atomic.AtomicInteger captures) {
        return new StandInPaymentProvider() {
            @Override
            public CaptureResult capture(CaptureRequest request) {
                captures.incrementAndGet();
                return super.capture(request);
            }
        };
    }

    @Test
    void capturePaymentTest() {
        // ORD-003 (data/jpa/Payment/3.json): AUTHORIZED, pm_ok. ORD-006 is pm_capture_fail: its capture is refused
        var captures = new java.util.concurrent.atomic.AtomicInteger();
        var service = context.paymentsProcessingService(
                capturesCounted(captures), com.arcadiaeditions.common.TestFlowProperties.defaults());

        var payment = service.capturePayment(new CapturePaymentInput().setOrderId("ORD-003"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.CAPTURED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), payment.getCapturedAt());
        org.junit.jupiter.api.Assertions.assertEquals("STANDIN-ORD-003", payment.getProviderReference());
        org.junit.jupiter.api.Assertions.assertEquals(1, captures.get());
        org.junit.jupiter.api.Assertions.assertEquals(
                PaymentStatus.CAPTURED,
                paymentRepository.findByOrderId("ORD-003").orElseThrow().getStatus());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-003", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-003", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("customer003@example.com", event.getCustomerEmail());
        org.junit.jupiter.api.Assertions.assertEquals(0, new java.math.BigDecimal("59.90").compareTo(event.getAmount()));
        org.junit.jupiter.api.Assertions.assertEquals("EUR", event.getCurrency());
        org.junit.jupiter.api.Assertions.assertEquals("STANDIN-ORD-003", event.getProviderReference());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getCapturedAt());
    }

    @Test
    void capturePaymentRedeliveryIsNoOpTest() {
        // ORD-001: already CAPTURED
        var captures = new java.util.concurrent.atomic.AtomicInteger();
        var service = context.paymentsProcessingService(
                capturesCounted(captures), com.arcadiaeditions.common.TestFlowProperties.defaults());
        var before = paymentRepository.findByOrderId("ORD-001").orElseThrow().getCapturedAt();

        var payment = service.capturePayment(new CapturePaymentInput().setOrderId("ORD-001"));

        org.junit.jupiter.api.Assertions.assertEquals(PaymentStatus.CAPTURED, payment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(before, payment.getCapturedAt());
        org.junit.jupiter.api.Assertions.assertEquals(0, captures.get());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void voidPaymentTest() { // TODO: implement this test
    }

    @Test
    void getPaymentStatusTest() { // TODO: implement this test
    }

    @Test
    void sharedConfigClockIsFixedTest() {
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-10-14T10:00:00Z"), context.clock().instant());
    }

    @Test
    void businessIdHasPrefixAndUuidTest() {
        var id = com.arcadiaeditions.common.BusinessIds.payment();
        org.junit.jupiter.api.Assertions.assertTrue(id.startsWith("PAY-"));
        java.util.UUID.fromString(id.substring(4));
    }
}
