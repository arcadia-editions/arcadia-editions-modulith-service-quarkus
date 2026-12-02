package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.fulfillment.shipping.config.*;
import com.arcadiaeditions.fulfillment.shipping.domain.*;
import com.arcadiaeditions.fulfillment.shipping.dtos.*;
import com.arcadiaeditions.fulfillment.shipping.inmemory.*;
import com.arcadiaeditions.fulfillment.shipping.mappers.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for FulfillmentShippingService.
 */
public class FulfillmentShippingServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final FulfillmentShippingService fulfillmentShippingService = context.fulfillmentShippingService();

    final FulfillmentRepositoryInMemory fulfillmentRepository = context.fulfillmentRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    static final Instant NOW = Instant.parse("2026-10-14T10:00:00Z");

    /** OrderConfirmed of ORD-004 (data.sql: CUST-004, SKU-002x1 + SKU-003x1, postal 28004). */
    static ScheduleFulfillmentInput scheduleInputOrd004() {
        return new ScheduleFulfillmentInput()
                .setOrderId("ORD-004")
                .setCustomerId("CUST-004")
                .setShippingAddress(new ShippingAddressInput()
                        .setName("Arcadia Customer")
                        .setLine1("1 Book Lane")
                        .setCity("Madrid")
                        .setPostalCode("28004")
                        .setCountry("ES"))
                .setItems(java.util.List.of(
                        new FulfillmentItemInput().setSku("SKU-002").setQuantity(1),
                        new FulfillmentItemInput().setSku("SKU-003").setQuantity(1)));
    }

    java.util.List<Fulfillment> fulfillmentsOf(String orderId) {
        return fulfillmentRepository.findAll().stream()
                .filter(f -> orderId.equals(f.getOrderId()))
                .toList();
    }

    @Test
    void scheduleFulfillmentTest() {
        // ORD-004: order confirmed, no Fulfillment yet, non-trigger postal code: scheduled
        org.junit.jupiter.api.Assertions.assertTrue(fulfillmentsOf("ORD-004").isEmpty());

        var fulfillment = fulfillmentShippingService.scheduleFulfillment(scheduleInputOrd004());

        var saved = fulfillmentsOf("ORD-004");
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), fulfillment);
        org.junit.jupiter.api.Assertions.assertNotNull(fulfillment.getId());
        org.junit.jupiter.api.Assertions.assertNotNull(fulfillment.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertTrue(
                fulfillment.getFulfillmentId().startsWith("FUL-"), fulfillment.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.SCHEDULED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, fulfillment.getScheduledAt());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-004", fulfillment.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(
                "28004", fulfillment.getShippingAddress().getPostalCode());
        org.junit.jupiter.api.Assertions.assertEquals("ES", fulfillment.getShippingAddress().getCountry());
        org.junit.jupiter.api.Assertions.assertEquals(2, fulfillment.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals(
                "SKU-002", fulfillment.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(
                1, fulfillment.getItems().get(0).getQuantity());
        org.junit.jupiter.api.Assertions.assertNull(fulfillment.getFailedAt());
        org.junit.jupiter.api.Assertions.assertNull(fulfillment.getFailureReason());
        org.junit.jupiter.api.Assertions.assertNull(fulfillment.getPaymentCapturedAt());
        org.junit.jupiter.api.Assertions.assertNull(fulfillment.getReadyAt());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentScheduled) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(fulfillment.getFulfillmentId(), event.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-004", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-004", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, event.getScheduledAt());
    }

    @Test
    void scheduleFulfillmentFailedTest() {
        // ORD-005: confirmed, no Fulfillment, postal 00000: carrier_unavailable
        org.junit.jupiter.api.Assertions.assertTrue(fulfillmentsOf("ORD-005").isEmpty());
        var input = new ScheduleFulfillmentInput()
                .setOrderId("ORD-005")
                .setCustomerId("CUST-005")
                .setShippingAddress(new ShippingAddressInput()
                        .setName("Arcadia Customer")
                        .setLine1("1 Book Lane")
                        .setCity("Madrid")
                        .setPostalCode("00000")
                        .setCountry("ES"))
                .setItems(java.util.List.of(new FulfillmentItemInput().setSku("SKU-002").setQuantity(1)));

        var fulfillment = fulfillmentShippingService.scheduleFulfillment(input);

        var saved = fulfillmentsOf("ORD-005");
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), fulfillment);
        org.junit.jupiter.api.Assertions.assertTrue(fulfillment.getFulfillmentId().startsWith("FUL-"));
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.FAILED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("carrier_unavailable", fulfillment.getFailureReason());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, fulfillment.getFailedAt());
        org.junit.jupiter.api.Assertions.assertNull(fulfillment.getScheduledAt());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentFailed) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(fulfillment.getFulfillmentId(), event.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-005", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-005", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("carrier_unavailable", event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, event.getFailedAt());

        // redelivery: no change, no second event
        context.eventPublisher().getEvents().clear();
        var again = fulfillmentShippingService.scheduleFulfillment(input);
        org.junit.jupiter.api.Assertions.assertSame(fulfillment, again);
        org.junit.jupiter.api.Assertions.assertEquals(1, fulfillmentsOf("ORD-005").size());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void scheduleFulfillmentRedeliveryIsNoOpTest() {
        // ORD-001 (data/jpa/Fulfillment/1.json): FUL-001 exists, SCHEDULED, paymentCapturedAt set
        var before = fulfillmentsOf("ORD-001");
        org.junit.jupiter.api.Assertions.assertEquals(1, before.size());
        var existing = before.get(0);
        var count = fulfillmentRepository.findAll().size();

        var input = new ScheduleFulfillmentInput()
                .setOrderId("ORD-001")
                .setCustomerId("CUST-001")
                .setShippingAddress(new ShippingAddressInput()
                        .setName("Arcadia Customer")
                        .setLine1("1 Book Lane")
                        .setCity("Madrid")
                        .setPostalCode("28001")
                        .setCountry("ES"))
                .setItems(java.util.List.of(new FulfillmentItemInput().setSku("SKU-001").setQuantity(1)));
        var fulfillment = fulfillmentShippingService.scheduleFulfillment(input);

        org.junit.jupiter.api.Assertions.assertSame(existing, fulfillment);
        org.junit.jupiter.api.Assertions.assertEquals("FUL-001", fulfillment.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.SCHEDULED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-09-26T13:06:00Z"), fulfillment.getScheduledAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-09-26T13:06:35Z"), fulfillment.getPaymentCapturedAt());
        org.junit.jupiter.api.Assertions.assertEquals(count, fulfillmentRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void scheduleFulfillmentSecondDeliveryIsNoOpTest() {
        // OrderConfirmed of ORD-004 delivered twice: one Fulfillment, one FulfillmentScheduled
        var first = fulfillmentShippingService.scheduleFulfillment(scheduleInputOrd004());
        context.eventPublisher().getEvents().clear();

        var second = fulfillmentShippingService.scheduleFulfillment(scheduleInputOrd004());

        org.junit.jupiter.api.Assertions.assertSame(first, second);
        org.junit.jupiter.api.Assertions.assertEquals(1, fulfillmentsOf("ORD-004").size());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void standInFulfillmentDecisionTest() {
        // data.sql assumption: shipping postal code 00000 fails carrier_unavailable; any other value is scheduled
        var decision = context.fulfillmentDecision();
        var items = java.util.List.of(new FulfillmentDecision.Item("SKU-002", 1));

        var failed = decision.decide(new FulfillmentDecision.DecisionRequest("ORD-005", "00000", "ES", items));
        org.junit.jupiter.api.Assertions.assertFalse(failed.scheduled());
        org.junit.jupiter.api.Assertions.assertEquals("carrier_unavailable", failed.reason());

        var scheduled =
                decision.decide(new FulfillmentDecision.DecisionRequest("ORD-004", "28004", "ES", items));
        org.junit.jupiter.api.Assertions.assertTrue(scheduled.scheduled());
        org.junit.jupiter.api.Assertions.assertNull(scheduled.reason());
    }

    static RecordPaymentCapturedInput capturedInput(String orderId, Instant capturedAt) {
        return new RecordPaymentCapturedInput().setOrderId(orderId).setCapturedAt(capturedAt);
    }

    @Test
    void recordPaymentCapturedTest() {
        // ORD-023: SCHEDULED, no paymentCapturedAt
        var capturedAt = Instant.parse("2026-10-14T09:50:48Z");

        var fulfillment = fulfillmentShippingService.recordPaymentCaptured(capturedInput("ORD-023", capturedAt));

        org.junit.jupiter.api.Assertions.assertNotNull(fulfillment);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-023", fulfillment.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(capturedAt, fulfillment.getPaymentCapturedAt());
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.SCHEDULED, fulfillment.getStatus());
        var stored = fulfillmentsOf("ORD-023");
        org.junit.jupiter.api.Assertions.assertEquals(1, stored.size());
        org.junit.jupiter.api.Assertions.assertEquals(capturedAt, stored.get(0).getPaymentCapturedAt());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void recordPaymentCapturedRedeliveryIsNoOpTest() {
        // ORD-001: paymentCapturedAt already set (2026-09-26T13:06:35Z)
        var fulfillment = fulfillmentShippingService.recordPaymentCaptured(
                capturedInput("ORD-001", Instant.parse("2026-10-14T09:59:00Z")));

        org.junit.jupiter.api.Assertions.assertNotNull(fulfillment);
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-09-26T13:06:35Z"), fulfillment.getPaymentCapturedAt());
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.SCHEDULED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void recordPaymentCapturedWithoutFulfillmentTest() {
        // ORD-014: no Fulfillment
        var before = fulfillmentRepository.findAll().size();

        var fulfillment = fulfillmentShippingService.recordPaymentCaptured(capturedInput("ORD-014", NOW));

        org.junit.jupiter.api.Assertions.assertNull(fulfillment);
        org.junit.jupiter.api.Assertions.assertEquals(before, fulfillmentRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void recordPaymentCapturedNotScheduledIsNoOpTest() {
        // ORD-007: FAILED fulfillment
        var fulfillment = fulfillmentShippingService.recordPaymentCaptured(capturedInput("ORD-007", NOW));

        org.junit.jupiter.api.Assertions.assertNotNull(fulfillment);
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.FAILED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertNull(fulfillment.getPaymentCapturedAt());
    }

    Long idOf(String orderId) {
        return fulfillmentsOf(orderId).get(0).getId();
    }

    @Test
    void markReadyToShipTest() {
        // ORD-001: SCHEDULED, paymentCapturedAt set
        var fulfillment = fulfillmentShippingService.markReadyToShip(idOf("ORD-001"));

        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.READY_TO_SHIP, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, fulfillment.getReadyAt());
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentReadyToShip) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("FUL-001", event.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-001", event.getOrderId());
    }

    @Test
    void markReadyToShipRefusedUntilPaymentCapturedTest() {
        // ORD-006 and ORD-023: SCHEDULED, paymentCapturedAt null
        for (var orderId : java.util.List.of("ORD-006", "ORD-023")) {
            var ex = org.junit.jupiter.api.Assertions.assertThrows(
                    PaymentNotCapturedException.class, () -> fulfillmentShippingService.markReadyToShip(idOf(orderId)));
            org.junit.jupiter.api.Assertions.assertTrue(ex.getMessage().contains("payment not captured yet"));
            var stored = fulfillmentsOf(orderId).get(0);
            org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.SCHEDULED, stored.getStatus());
            org.junit.jupiter.api.Assertions.assertNull(stored.getReadyAt());
        }
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void markReadyToShipAfterCaptureTest() {
        // ORD-023: refused, then PaymentCaptured recorded, then accepted
        var id = idOf("ORD-023");
        org.junit.jupiter.api.Assertions.assertThrows(
                PaymentNotCapturedException.class, () -> fulfillmentShippingService.markReadyToShip(id));
        fulfillmentShippingService.recordPaymentCaptured(capturedInput("ORD-023", NOW));

        var fulfillment = fulfillmentShippingService.markReadyToShip(id);

        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.READY_TO_SHIP, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(
                1, context.eventPublisher().getEvents().size());
    }

    @Test
    void markReadyToShipNotScheduledTest() {
        // ORD-007: FAILED
        var id = idOf("ORD-007");
        org.junit.jupiter.api.Assertions.assertThrows(
                FulfillmentTransitions.InvalidStateTransitionException.class,
                () -> fulfillmentShippingService.markReadyToShip(id));
    }

    static CancelFulfillmentInput cancelInput(String orderId) {
        return new CancelFulfillmentInput().setOrderId(orderId).setReason("PAYMENT_VOIDED");
    }

    @Test
    void cancelFulfillmentTest() {
        // ORD-013: SCHEDULED, OrderCancelled after capture failure
        var fulfillment = fulfillmentShippingService.cancelFulfillment(cancelInput("ORD-013"));

        org.junit.jupiter.api.Assertions.assertNotNull(fulfillment);
        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.CANCELLED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_VOIDED", fulfillment.getCancellationReason());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, fulfillment.getCancelledAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                FulfillmentStatus.CANCELLED, fulfillmentsOf("ORD-013").get(0).getStatus());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentCancelled) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(fulfillment.getFulfillmentId(), event.getFulfillmentId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-013", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_VOIDED", event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(NOW, event.getCancelledAt());
    }

    @Test
    void cancelFulfillmentReadyToShipTest() {
        // ORD-023 made READY_TO_SHIP: also cancellable
        fulfillmentShippingService.recordPaymentCaptured(capturedInput("ORD-023", NOW));
        fulfillmentShippingService.markReadyToShip(idOf("ORD-023"));
        context.eventPublisher().getEvents().clear();

        var fulfillment = fulfillmentShippingService.cancelFulfillment(cancelInput("ORD-023"));

        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.CANCELLED, fulfillment.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(
                1, context.eventPublisher().getEvents().size());
    }

    @Test
    void cancelFulfillmentRedeliveryIsNoOpTest() {
        // ORD-024: already CANCELLED
        var before = fulfillmentsOf("ORD-024").get(0);
        var cancelledAt = before.getCancelledAt();

        fulfillmentShippingService.cancelFulfillment(cancelInput("ORD-024"));

        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.CANCELLED, before.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(cancelledAt, before.getCancelledAt());
        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_VOIDED", before.getCancellationReason());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void cancelFulfillmentFailedIsNoOpTest() {
        // ORD-019: FAILED stays FAILED
        var failed = fulfillmentsOf("ORD-019").get(0);

        fulfillmentShippingService.cancelFulfillment(cancelInput("ORD-019"));

        org.junit.jupiter.api.Assertions.assertEquals(FulfillmentStatus.FAILED, failed.getStatus());
        org.junit.jupiter.api.Assertions.assertNull(failed.getCancelledAt());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void cancelFulfillmentWithoutFulfillmentTest() {
        // ORD-014: cancelled by decline, no Fulfillment
        var count = fulfillmentRepository.findAll().size();

        org.junit.jupiter.api.Assertions.assertNull(fulfillmentShippingService.cancelFulfillment(cancelInput("ORD-014")));

        org.junit.jupiter.api.Assertions.assertEquals(
                count, fulfillmentRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertTrue(
                context.eventPublisher().getEvents().isEmpty());
    }
}
