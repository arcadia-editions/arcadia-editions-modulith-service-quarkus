package com.arcadiaeditions.catalog.inventory.service.impl;

import com.arcadiaeditions.catalog.inventory.config.*;
import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.inmemory.*;
import com.arcadiaeditions.catalog.inventory.service.*;
import com.arcadiaeditions.catalog.inventory.service.dtos.*;
import com.arcadiaeditions.catalog.inventory.service.impl.mappers.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for InventoryService.
 */
public class InventoryServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final InventoryService inventoryService = context.inventoryService();

    final StockReservationRepositoryInMemory stockReservationRepository = context.stockReservationRepository();
    final InventoryPositionRepositoryInMemory inventoryPositionRepository = context.inventoryPositionRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    private InventoryPosition position(String sku) {
        return inventoryPositionRepository.findAll().stream()
                .filter(p -> p.getSku().equals(sku))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void reserveStockTest() {
        // fixtures: SKU-001 available 9, reserved 0; SKU-002 available 20, reserved 7
        var input = new ReserveStockInput()
                .setOrderId("ORD-NEW")
                .addItems(new ReserveStockItemInput().setSku("SKU-001").setQuantity(2))
                .addItems(new ReserveStockItemInput().setSku("SKU-002").setQuantity(3));

        var result = inventoryService.reserveStock(input);

        var now = context.clock().instant();
        var expiresAt = now.plus(Duration.ofMinutes(10));
        org.junit.jupiter.api.Assertions.assertEquals(ReserveStockOutcome.RESERVED, result.getOutcome());
        org.junit.jupiter.api.Assertions.assertNull(result.getUnavailable());
        var reserved = result.getReserved();
        org.junit.jupiter.api.Assertions.assertEquals("ORD-NEW", reserved.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(expiresAt, reserved.getExpiresAt());
        org.junit.jupiter.api.Assertions.assertEquals(2, reserved.getReservations().size());
        for (var line : reserved.getReservations()) {
            org.junit.jupiter.api.Assertions.assertNotNull(line.getReservationId());
            org.junit.jupiter.api.Assertions.assertEquals(now, line.getReservedAt());
        }
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("SKU-001", "SKU-002"),
                reserved.getReservations().stream().map(StockReservedLine::getSku).toList());
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of(2, 3),
                reserved.getReservations().stream().map(StockReservedLine::getQuantity).toList());

        var saved = stockReservationRepository.findAll().stream()
                .filter(r -> "ORD-NEW".equals(r.getOrderId()))
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(2, saved.size());
        for (var r : saved) {
            org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RESERVED, r.getStatus());
            org.junit.jupiter.api.Assertions.assertEquals(now, r.getReservedAt());
            org.junit.jupiter.api.Assertions.assertEquals(expiresAt, r.getExpiresAt());
        }

        org.junit.jupiter.api.Assertions.assertEquals(7, position("SKU-001").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(2, position("SKU-001").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(17, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(10, position("SKU-002").getReservedQuantity());
    }

    @Test
    void reserveStockUnavailableTest() {
        // fixtures: SKU-001 available 9; SKU-003 available 2; SKU-004 available 0
        var input = new ReserveStockInput()
                .setOrderId("ORD-NEW")
                .addItems(new ReserveStockItemInput().setSku("SKU-001").setQuantity(1))
                .addItems(new ReserveStockItemInput().setSku("SKU-003").setQuantity(3))
                .addItems(new ReserveStockItemInput().setSku("SKU-004").setQuantity(1));
        var before = inventoryPositionRepository.findAll().stream()
                .map(p -> p.getSku() + ":" + p.getAvailableQuantity() + "/" + p.getReservedQuantity() + "/"
                        + p.getSoldQuantity())
                .sorted()
                .toList();
        var reservationsBefore = stockReservationRepository.findAll().size();

        var result = inventoryService.reserveStock(input);

        org.junit.jupiter.api.Assertions.assertEquals(ReserveStockOutcome.UNAVAILABLE, result.getOutcome());
        org.junit.jupiter.api.Assertions.assertNull(result.getReserved());
        var unavailable = result.getUnavailable();
        org.junit.jupiter.api.Assertions.assertEquals("ORD-NEW", unavailable.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("SKU-003", "SKU-004"),
                unavailable.getUnavailableItems().stream().map(StockUnavailableLine::getSku).toList());
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of(3, 1),
                unavailable.getUnavailableItems().stream()
                        .map(StockUnavailableLine::getRequestedQuantity)
                        .toList());
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of(2, 0),
                unavailable.getUnavailableItems().stream()
                        .map(StockUnavailableLine::getAvailableQuantity)
                        .toList());

        org.junit.jupiter.api.Assertions.assertEquals(reservationsBefore, stockReservationRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertTrue(reservationsOf("ORD-NEW").isEmpty());
        var after = inventoryPositionRepository.findAll().stream()
                .map(p -> p.getSku() + ":" + p.getAvailableQuantity() + "/" + p.getReservedQuantity() + "/"
                        + p.getSoldQuantity())
                .sorted()
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(before, after);
    }

    @Test
    void releaseStockTest() {
        // fixtures: ORD-010 one RESERVED line SKU-002 x1; SKU-002 available 20, reserved 7, sold 6
        var result = inventoryService.releaseStock(
                new ReleaseStockInput().setOrderId("ORD-010").setReason(StockReleaseReason.PAYMENT_DECLINED));

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        var reservations = reservationsOf("ORD-010");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(now, reservations.get(0).getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                StockReleaseReason.PAYMENT_DECLINED, reservations.get(0).getReleaseReason());

        org.junit.jupiter.api.Assertions.assertEquals(21, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-010", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_DECLINED, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(now, event.getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals("RES-012", event.getItems().get(0).getReservationId());
        org.junit.jupiter.api.Assertions.assertEquals("SKU-002", event.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().get(0).getQuantity());
    }

    @Test
    void releaseStockOnPaymentRetryExhaustedTest() {
        // fixtures: ORD-011 one RESERVED line SKU-002 x1; gateway reason is not the release reason
        var retryExhausted = new com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted()
                .setOrderId("ORD-011")
                .setReason("processor_unavailable");
        var input = org.mapstruct.factory.Mappers.getMapper(
                        com.arcadiaeditions.catalog.inventory.events.processing.mappers
                                .PaymentsProcessingEventsListenerMapper.class)
                .asReleaseStockInput(retryExhausted);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-011", input.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_RETRY_EXHAUSTED, input.getReason());

        var result = inventoryService.releaseStock(input);

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        var reservations = reservationsOf("ORD-011");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(now, reservations.get(0).getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                StockReleaseReason.PAYMENT_RETRY_EXHAUSTED, reservations.get(0).getReleaseReason());

        org.junit.jupiter.api.Assertions.assertEquals(21, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-011", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_RETRY_EXHAUSTED, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(now, event.getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals("RES-013", event.getItems().get(0).getReservationId());
        org.junit.jupiter.api.Assertions.assertEquals("SKU-002", event.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().get(0).getQuantity());
    }

    @Test
    void releaseStockOnPaymentDeclinedTest() {
        // fixtures: ORD-010 one RESERVED line SKU-002 x1; gateway reason is not the release reason
        var declined = new com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined()
                .setOrderId("ORD-010")
                .setReason("card_declined");
        var input = org.mapstruct.factory.Mappers.getMapper(
                        com.arcadiaeditions.catalog.inventory.events.processing.mappers
                                .PaymentsProcessingEventsListenerMapper.class)
                .asReleaseStockInput(declined);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-010", input.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_DECLINED, input.getReason());

        var result = inventoryService.releaseStock(input);

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        var reservations = reservationsOf("ORD-010");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(now, reservations.get(0).getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                StockReleaseReason.PAYMENT_DECLINED, reservations.get(0).getReleaseReason());

        org.junit.jupiter.api.Assertions.assertEquals(21, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-010", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_DECLINED, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(now, event.getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals("RES-012", event.getItems().get(0).getReservationId());
        org.junit.jupiter.api.Assertions.assertEquals("SKU-002", event.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().get(0).getQuantity());
    }

    @Test
    void releaseStockOnPaymentVoidedTest() {
        // fixtures: ORD-016 one CONFIRMED line SKU-002 x1; void reason is not the release reason.
        // sold goes back to available, reserved stays.
        var voided = new com.arcadiaeditions.payments.processing.domain.event.PaymentVoided()
                .setOrderId("ORD-016")
                .setReason("carrier_unavailable");
        var input = org.mapstruct.factory.Mappers.getMapper(
                        com.arcadiaeditions.catalog.inventory.events.processing.mappers
                                .PaymentsProcessingEventsListenerMapper.class)
                .asReleaseStockInput(voided);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-016", input.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_VOIDED, input.getReason());

        var result = inventoryService.releaseStock(input);

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        var reservations = reservationsOf("ORD-016");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(now, reservations.get(0).getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                StockReleaseReason.PAYMENT_VOIDED, reservations.get(0).getReleaseReason());

        org.junit.jupiter.api.Assertions.assertEquals(21, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(7, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(5, position("SKU-002").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-016", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_VOIDED, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(now, event.getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals("RES-018", event.getItems().get(0).getReservationId());
        org.junit.jupiter.api.Assertions.assertEquals("SKU-002", event.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().get(0).getQuantity());
    }

    @Test
    void releaseStockOnPaymentVoidFailedTest() {
        // fixtures: ORD-025 one CONFIRMED line SKU-005 x1; void failure reason is not the release reason.
        // sold goes back to available, reserved stays.
        var voidFailed = new com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed()
                .setOrderId("ORD-025")
                .setReason("carrier_unavailable");
        var input = org.mapstruct.factory.Mappers.getMapper(
                        com.arcadiaeditions.catalog.inventory.events.processing.mappers
                                .PaymentsProcessingEventsListenerMapper.class)
                .asReleaseStockInput(voidFailed);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-025", input.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_VOID_FAILED, input.getReason());

        var result = inventoryService.releaseStock(input);

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        var reservations = reservationsOf("ORD-025");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(now, reservations.get(0).getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                StockReleaseReason.PAYMENT_VOID_FAILED, reservations.get(0).getReleaseReason());

        org.junit.jupiter.api.Assertions.assertEquals(7, position("SKU-005").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(2, position("SKU-005").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(1, position("SKU-005").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-025", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_VOID_FAILED, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(now, event.getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals("RES-026", event.getItems().get(0).getReservationId());
        org.junit.jupiter.api.Assertions.assertEquals("SKU-005", event.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().get(0).getQuantity());
    }

    @Test
    void releaseStockConfirmedLinesTest() {
        // fixtures: ORD-004 CONFIRMED SKU-002 x1 and SKU-003 x1: stock leaves sold, back to available
        var before2 = position("SKU-002");
        var avail2 = before2.getAvailableQuantity();
        var reserved2 = before2.getReservedQuantity();
        var sold2 = before2.getSoldQuantity();
        var before3 = position("SKU-003");
        var avail3 = before3.getAvailableQuantity();
        var reserved3 = before3.getReservedQuantity();
        var sold3 = before3.getSoldQuantity();

        var result = inventoryService.releaseStock(
                new ReleaseStockInput().setOrderId("ORD-004").setReason(StockReleaseReason.PAYMENT_DECLINED));

        org.junit.jupiter.api.Assertions.assertEquals(2, result.size());
        for (var r : reservationsOf("ORD-004")) {
            org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, r.getStatus());
            org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.PAYMENT_DECLINED, r.getReleaseReason());
        }
        org.junit.jupiter.api.Assertions.assertEquals(avail2 + 1, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(reserved2, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(sold2 - 1, position("SKU-002").getSoldQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(avail3 + 1, position("SKU-003").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(reserved3, position("SKU-003").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(sold3 - 1, position("SKU-003").getSoldQuantity());
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        org.junit.jupiter.api.Assertions.assertEquals(
                2,
                ((com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0))
                        .getItems()
                        .size());
    }

    @Test
    void releaseStockAlreadyReleasedTest() {
        // fixtures: ORD-018 already RELEASED (reason differs from the input): no-op, no event
        var before = position("SKU-002").getAvailableQuantity();
        var releasedAt = reservationsOf("ORD-018").get(0).getReleasedAt();

        var result = inventoryService.releaseStock(
                new ReleaseStockInput().setOrderId("ORD-018").setReason(StockReleaseReason.PAYMENT_VOIDED));

        org.junit.jupiter.api.Assertions.assertTrue(result.isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
        org.junit.jupiter.api.Assertions.assertEquals(before, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(
                releasedAt, reservationsOf("ORD-018").get(0).getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(
                StockReleaseReason.PAYMENT_DECLINED,
                reservationsOf("ORD-018").get(0).getReleaseReason());
    }

    @Test
    void releaseStockTwiceTest() {
        var input = new ReleaseStockInput().setOrderId("ORD-010").setReason(StockReleaseReason.PAYMENT_DECLINED);
        inventoryService.releaseStock(input);
        var second = inventoryService.releaseStock(input);

        org.junit.jupiter.api.Assertions.assertTrue(second.isEmpty());
        org.junit.jupiter.api.Assertions.assertEquals(1, context.eventPublisher().getEvents().size());
        org.junit.jupiter.api.Assertions.assertEquals(21, position("SKU-002").getAvailableQuantity());
    }

    @Test
    void expireReservationTest() {
        // fixtures: ORD-027 one RESERVED line RES-028 SKU-005 x1, expired 09:55:27, no payment
        var before = position("SKU-005");
        int available = before.getAvailableQuantity();
        int reserved = before.getReservedQuantity();

        var result = inventoryService.expireReservation(new ExpireReservationInput().setOrderId("ORD-027"));

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(1, result.size());
        var line = reservationsOf("ORD-027").get(0);
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, line.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.RESERVATION_EXPIRED, line.getReleaseReason());
        org.junit.jupiter.api.Assertions.assertEquals(now, line.getReleasedAt());
        org.junit.jupiter.api.Assertions.assertEquals(available + 1, position("SKU-005").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(reserved - 1, position("SKU-005").getReservedQuantity());
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReleased) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-027", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(StockReleaseReason.RESERVATION_EXPIRED, event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals("RES-028", event.getItems().get(0).getReservationId());
    }

    @Test
    void expireReservationPaymentStartedTest() {
        // fixtures: ORD-028 RESERVED line past deadline, payment AUTHORIZATION_REQUESTED: payment owns the end
        var result = inventoryService.expireReservation(new ExpireReservationInput().setOrderId("ORD-028"));

        org.junit.jupiter.api.Assertions.assertTrue(result.isEmpty());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RESERVED, reservationsOf("ORD-028").get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void expireReservationBeforeDeadlineTest() {
        // fixtures: ORD-002 RESERVED lines expiring 10:00:02, after the fixed now 10:00:00; payments answers
        // NO_PAYMENT here, so only the deadline guard keeps the lines
        context.ordersWithPayment().remove("ORD-002");
        var result = inventoryService.expireReservation(new ExpireReservationInput().setOrderId("ORD-002"));

        org.junit.jupiter.api.Assertions.assertTrue(result.isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(reservationsOf("ORD-002").stream().allMatch(r -> r.getStatus() == ReservationStatus.RESERVED));
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void expireReservationNoReservedLineTest() {
        // late fire after the order's stock was released: no-op, no event
        inventoryService.releaseStock(
                new ReleaseStockInput().setOrderId("ORD-010").setReason(StockReleaseReason.PAYMENT_DECLINED));
        context.eventPublisher().getEvents().clear();

        var result = inventoryService.expireReservation(new ExpireReservationInput().setOrderId("ORD-010"));

        org.junit.jupiter.api.Assertions.assertTrue(result.isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void findByStatusAndExpiresAtLessThanEqualInMemoryTest() {
        // in-memory twin of the finder the ReservationExpired timer polls: RESERVED, expiresAt <= now (inclusive)
        var now = context.clock().instant();
        var due = stockReservationRepository.findByStatusAndExpiresAtLessThanEqual(ReservationStatus.RESERVED, now);
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("ORD-027", "ORD-028"), due.stream().map(StockReservation::getOrderId).toList());
        var atDeadline = stockReservationRepository.findByStatusAndExpiresAtLessThanEqual(
                ReservationStatus.RESERVED, Instant.parse("2026-10-14T09:55:27Z"));
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("ORD-027"), atDeadline.stream().map(StockReservation::getOrderId).toList());
    }

    private java.util.List<StockReservation> reservationsOf(String orderId) {
        return stockReservationRepository.findAll().stream()
                .filter(r -> orderId.equals(r.getOrderId()))
                .toList();
    }

    @Test
    void confirmStockReservationTest() {
        // fixtures: ORD-003 one RESERVED line SKU-002 x1; SKU-002 available 20, reserved 7, sold 6
        var result = inventoryService.confirmStockReservation(new ConfirmStockReservationInput().setOrderId("ORD-003"));

        var now = context.clock().instant();
        org.junit.jupiter.api.Assertions.assertEquals(ConfirmStockReservationOutcome.CONFIRMED, result.getOutcome());
        org.junit.jupiter.api.Assertions.assertNull(result.getNotHeld());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-003", result.getConfirmed().getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(now, result.getConfirmed().getConfirmedAt());

        var reservations = reservationsOf("ORD-003");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.CONFIRMED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(now, reservations.get(0).getConfirmedAt());

        org.junit.jupiter.api.Assertions.assertEquals(20, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(7, position("SKU-002").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReservationConfirmed) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals("ORD-003", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(now, event.getConfirmedAt());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().size());
        org.junit.jupiter.api.Assertions.assertEquals("RES-004", event.getItems().get(0).getReservationId());
        org.junit.jupiter.api.Assertions.assertEquals("SKU-002", event.getItems().get(0).getSku());
        org.junit.jupiter.api.Assertions.assertEquals(1, event.getItems().get(0).getQuantity());
    }

    @Test
    void confirmStockReservationTwoLinesTest() {
        // fixtures: ORD-002 RESERVED SKU-002 x2 and SKU-003 x1; SKU-003 available 2, reserved 1, sold 1
        var result = inventoryService.confirmStockReservation(new ConfirmStockReservationInput().setOrderId("ORD-002"));

        org.junit.jupiter.api.Assertions.assertEquals(ConfirmStockReservationOutcome.CONFIRMED, result.getOutcome());
        var reservations = reservationsOf("ORD-002");
        org.junit.jupiter.api.Assertions.assertEquals(2, reservations.size());
        for (var r : reservations) {
            org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.CONFIRMED, r.getStatus());
            org.junit.jupiter.api.Assertions.assertEquals(context.clock().instant(), r.getConfirmedAt());
        }
        org.junit.jupiter.api.Assertions.assertEquals(5, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(8, position("SKU-002").getSoldQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(2, position("SKU-003").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(0, position("SKU-003").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(2, position("SKU-003").getSoldQuantity());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.catalog.inventory.domain.events.StockReservationConfirmed) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(2, event.getItems().size());
    }

    @Test
    void confirmStockReservationNotHeldTest() {
        // fixtures: ORD-022 one RELEASED line SKU-002 x1 (released by the timer); SKU-002 available 20, reserved 7, sold 6
        var result = inventoryService.confirmStockReservation(new ConfirmStockReservationInput().setOrderId("ORD-022"));

        org.junit.jupiter.api.Assertions.assertEquals(ConfirmStockReservationOutcome.NOT_HELD, result.getOutcome());
        org.junit.jupiter.api.Assertions.assertNull(result.getConfirmed());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-022", result.getNotHeld().getOrderId());

        var reservations = reservationsOf("ORD-022");
        org.junit.jupiter.api.Assertions.assertEquals(1, reservations.size());
        org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RELEASED, reservations.get(0).getStatus());
        org.junit.jupiter.api.Assertions.assertNull(reservations.get(0).getConfirmedAt());

        org.junit.jupiter.api.Assertions.assertEquals(20, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(7, position("SKU-002").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(6, position("SKU-002").getSoldQuantity());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void businessIdHasPrefixAndUuidTest() {
        var id = com.arcadiaeditions.common.BusinessIds.reservation();
        org.junit.jupiter.api.Assertions.assertTrue(id.startsWith("RES-"));
        java.util.UUID.fromString(id.substring(4));
    }
}
