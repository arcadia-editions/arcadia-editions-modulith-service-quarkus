package com.arcadiaeditions.orders.checkout.core.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.orders.checkout.config.*;
import com.arcadiaeditions.orders.checkout.core.application.mappers.*;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.*;
import com.arcadiaeditions.orders.checkout.infrastructure.jpa.inmemory.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for OrdersCheckoutService.
 */
public class OrdersCheckoutServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final OrdersCheckoutService ordersCheckoutService = context.ordersCheckoutService();

    final OrderRepositoryInMemory orderRepository = context.orderRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void startOrderCheckoutReservedCreatesOrderAndEmitsOrderCreatedTest() {
        var input = new StartOrderCheckoutInput()
                .setCustomerId("CUS-NEW")
                .setCustomerEmail("new@example.com")
                .setPaymentMethodId("pm_ok")
                .setCurrency("EUR")
                .addItems(new OrderItemInput().setSku("SKU-001").setQuantity(2).setUnitPrice(new java.math.BigDecimal("10.50")))
                .addItems(new OrderItemInput().setSku("SKU-002").setQuantity(1).setUnitPrice(new java.math.BigDecimal("5.00")))
                .setShippingAddress(new ShippingAddressInput()
                        .setName("Ada")
                        .setLine1("Calle 1")
                        .setCity("Madrid")
                        .setPostalCode("28001")
                        .setCountry("ES"));

        var order = ordersCheckoutService.startOrderCheckout(input);

        assertTrue(order.getOrderId().startsWith("ORD-"));
        assertEquals(OrderStatus.CREATED, order.getStatus());
        assertEquals(new java.math.BigDecimal("26.00"), order.getTotalAmount());
        assertEquals("EUR", order.getCurrency());
        assertEquals(2, order.getItems().size());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), order.getCreatedAt());
        assertNotNull(order.getId());
        assertNotNull(orderRepository.findById(order.getId()));

        var events = context.eventPublisher().getEvents();
        assertEquals(1, events.size());
        var created = (com.arcadiaeditions.orders.checkout.core.domain.events.OrderCreated) events.get(0);
        assertEquals(order.getOrderId(), created.getOrderId());
        assertEquals(new java.math.BigDecimal("26.00"), created.getAmount());
        assertEquals("EUR", created.getCurrency());
        assertEquals("pm_ok", created.getPaymentMethodId());

        // stock reserved: SKU-001 avail 9 -> 7
        var position = context.inventoryContext().inventoryPositionRepository().findBySku("SKU-001").orElseThrow();
        assertEquals(7, position.getAvailableQuantity());
    }

    @Test
    void startOrderCheckoutUnavailablePersistsNothingAndEmitsStockUnavailableTest() {
        var ordersBefore = orderRepository.findAll().size();
        var input = new StartOrderCheckoutInput()
                .setCustomerId("CUS-NEW")
                .setCustomerEmail("new@example.com")
                .setPaymentMethodId("pm_ok")
                .setCurrency("EUR")
                .addItems(new OrderItemInput().setSku("SKU-001").setQuantity(100).setUnitPrice(new java.math.BigDecimal("10.50")))
                .addItems(new OrderItemInput().setSku("SKU-004").setQuantity(1).setUnitPrice(new java.math.BigDecimal("5.00")))
                .addItems(new OrderItemInput().setSku("SKU-002").setQuantity(1).setUnitPrice(new java.math.BigDecimal("5.00")))
                .setShippingAddress(new ShippingAddressInput()
                        .setName("Ada")
                        .setLine1("Calle 1")
                        .setCity("Madrid")
                        .setPostalCode("28001")
                        .setCountry("ES"));

        var thrown = assertThrows(StockUnavailableException.class, () -> ordersCheckoutService.startOrderCheckout(input));

        assertEquals(ordersBefore, orderRepository.findAll().size());
        var events = context.eventPublisher().getEvents();
        assertEquals(1, events.size());
        var event = (com.arcadiaeditions.orders.checkout.core.domain.events.StockUnavailable) events.get(0);
        assertTrue(event.getOrderId().startsWith("ORD-"));
        assertEquals(event.getOrderId(), thrown.getEvent().getOrderId());
        assertEquals("CUS-NEW", event.getCustomerId());
        assertEquals("new@example.com", event.getCustomerEmail());
        assertEquals(2, event.getUnavailableItems().size());
        var sku001 = event.getUnavailableItems().stream().filter(i -> i.getSku().equals("SKU-001")).findFirst().orElseThrow();
        assertEquals(100, sku001.getRequestedQuantity());
        assertEquals(9, sku001.getAvailableQuantity());
        var sku004 = event.getUnavailableItems().stream().filter(i -> i.getSku().equals("SKU-004")).findFirst().orElseThrow();
        assertEquals(0, sku004.getAvailableQuantity());
        // nothing reserved
        var position = context.inventoryContext().inventoryPositionRepository().findBySku("SKU-002").orElseThrow();
        assertEquals(20, position.getAvailableQuantity());
    }

    @Test
    void confirmOrderConfirmedMovesToConfirmedAndEmitsOrderConfirmedTest() {
        var order = ordersCheckoutService.confirmOrder(new ConfirmOrderInput().setOrderId("ORD-003"));

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), order.getConfirmedAt());
        assertEquals(OrderStatus.CONFIRMED, orderRepository.findByOrderId("ORD-003").orElseThrow().getStatus());

        var events = context.eventPublisher().getEvents();
        assertEquals(1, events.size());
        var confirmed = (com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmed) events.get(0);
        assertEquals("ORD-003", confirmed.getOrderId());
        assertEquals("CUST-003", confirmed.getCustomerId());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), confirmed.getConfirmedAt());
        assertEquals(1, confirmed.getItems().size());
        assertEquals("SKU-002", confirmed.getItems().get(0).getSku());
        assertEquals(1, confirmed.getItems().get(0).getQuantity());
        assertEquals("28003", confirmed.getShippingAddress().getPostalCode());

        var reservations = context.inventoryContext().stockReservationRepository().findByOrderId("ORD-003");
        assertTrue(reservations.stream().allMatch(r -> r.getStatus()
                == com.arcadiaeditions.catalog.inventory.domain.ReservationStatus.CONFIRMED));
    }

    @Test
    void confirmOrderRedeliveryOnConfirmedReturnsOrderWithoutEventTest() {
        var order = ordersCheckoutService.confirmOrder(new ConfirmOrderInput().setOrderId("ORD-004"));

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals("ORD-004", order.getOrderId());
        assertEquals(0, context.eventPublisher().getEvents().size());
    }

    @Test
    void confirmOrderOnCancelledEmitsOrderConfirmationRejectedOrderCancelledTest() {
        var order = ordersCheckoutService.confirmOrder(new ConfirmOrderInput().setOrderId("ORD-021"));

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(null, order.getConfirmedAt());
        assertEquals(OrderStatus.CANCELLED, orderRepository.findByOrderId("ORD-021").orElseThrow().getStatus());
        assertRejected("ORD-021", "CUST-021", "ORDER_CANCELLED");
    }

    @Test
    void confirmOrderStockNotHeldEmitsOrderConfirmationRejectedStockNotHeldTest() {
        var order = ordersCheckoutService.confirmOrder(new ConfirmOrderInput().setOrderId("ORD-022"));

        assertEquals(OrderStatus.CREATED, order.getStatus());
        assertEquals(null, order.getConfirmedAt());
        assertEquals(OrderStatus.CREATED, orderRepository.findByOrderId("ORD-022").orElseThrow().getStatus());
        assertRejected("ORD-022", "CUST-022", "STOCK_NOT_HELD");
    }

    private void assertRejected(String orderId, String customerId, String reason) {
        var events = context.eventPublisher().getEvents();
        assertEquals(1, events.size());
        var rejected = (com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmationRejected) events.get(0);
        assertEquals(orderId, rejected.getOrderId());
        assertEquals(customerId, rejected.getCustomerId());
        assertEquals(reason, rejected.getReason());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), rejected.getRejectedAt());
    }

    @Test
    void confirmOrderUnknownOrderNotFoundTest() {
        org.junit.jupiter.api.Assertions.assertThrows(
                java.util.NoSuchElementException.class,
                () -> ordersCheckoutService.confirmOrder(new ConfirmOrderInput().setOrderId("ORD-NOPE")));
    }

    @Test
    void cancelOrderCreatedMovesToCancelledAndEmitsOrderCancelledTest() {
        var order = ordersCheckoutService.cancelOrder(
                new CancelOrderInput().setOrderId("ORD-018").setReason("PAYMENT_DECLINED"));

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals("PAYMENT_DECLINED", order.getCancellationReason());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), order.getCancelledAt());
        var saved = orderRepository.findByOrderId("ORD-018").orElseThrow();
        assertEquals(OrderStatus.CANCELLED, saved.getStatus());

        var events = context.eventPublisher().getEvents();
        assertEquals(1, events.size());
        var cancelled = (com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled) events.get(0);
        assertEquals("ORD-018", cancelled.getOrderId());
        assertEquals("CUST-018", cancelled.getCustomerId());
        assertEquals("customer018@example.com", cancelled.getCustomerEmail());
        assertEquals("PAYMENT_DECLINED", cancelled.getReason());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), cancelled.getCancelledAt());
    }

    @Test
    void cancelOrderConfirmedMovesToCancelledTest() {
        var before = orderRepository.findByOrderId("ORD-017").orElseThrow();
        assertEquals(OrderStatus.CONFIRMED, before.getStatus());

        var order = ordersCheckoutService.cancelOrder(
                new CancelOrderInput().setOrderId("ORD-017").setReason("PAYMENT_VOIDED"));

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals("PAYMENT_VOIDED", order.getCancellationReason());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), order.getCancelledAt());
        var saved = orderRepository.findByOrderId("ORD-017").orElseThrow();
        assertEquals(OrderStatus.CANCELLED, saved.getStatus());
        assertEquals("PAYMENT_VOIDED", saved.getCancellationReason());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), saved.getCancelledAt());

        var events = context.eventPublisher().getEvents();
        assertEquals(1, events.size());
        var cancelled = (com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled) events.get(0);
        assertEquals("ORD-017", cancelled.getOrderId());
        assertEquals("CUST-017", cancelled.getCustomerId());
        assertEquals("customer017@example.com", cancelled.getCustomerEmail());
        assertEquals("PAYMENT_VOIDED", cancelled.getReason());
        assertEquals(Instant.parse("2026-10-14T10:00:00Z"), cancelled.getCancelledAt());
    }

    @Test
    void cancelOrderRedeliveryOnCancelledIsNoOpWithoutEventTest() {
        var before = orderRepository.findByOrderId("ORD-014").orElseThrow();
        var reasonBefore = before.getCancellationReason();
        var cancelledAtBefore = before.getCancelledAt();

        var order = ordersCheckoutService.cancelOrder(
                new CancelOrderInput().setOrderId("ORD-014").setReason("PAYMENT_RETRY_EXHAUSTED"));

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(reasonBefore, order.getCancellationReason());
        assertEquals(cancelledAtBefore, order.getCancelledAt());
        assertEquals(0, context.eventPublisher().getEvents().size());
    }

    @Test
    void cancelOrderUnknownOrderNotFoundTest() {
        assertThrows(
                java.util.NoSuchElementException.class,
                () -> ordersCheckoutService.cancelOrder(
                        new CancelOrderInput().setOrderId("ORD-NOPE").setReason("PAYMENT_DECLINED")));
    }

    @Test
    void getOrderTest() {
        Long id = 1L;
        var order = ordersCheckoutService.getOrder(id);
        assertNotNull(order);
    }

    @Test
    void sharedConfigClockIsFixedTest() {
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-10-14T10:00:00Z"), context.clock().instant());
    }

    @Test
    void businessIdHasPrefixAndUuidTest() {
        var id = com.arcadiaeditions.common.BusinessIds.order();
        org.junit.jupiter.api.Assertions.assertTrue(id.startsWith("ORD-"));
        java.util.UUID.fromString(id.substring(4));
    }
}
