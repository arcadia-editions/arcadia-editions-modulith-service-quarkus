package com.arcadiaeditions.orders.checkout.core.application;

import com.arcadiaeditions.orders.checkout.core.application.mappers.*;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import com.arcadiaeditions.orders.checkout.core.outbound.events.*;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.*;
import com.arcadiaeditions.catalog.inventory.service.InventoryService;
import com.arcadiaeditions.catalog.inventory.service.dtos.ReserveStockInput;
import com.arcadiaeditions.catalog.inventory.service.dtos.ReserveStockItemInput;
import com.arcadiaeditions.catalog.inventory.domain.ReserveStockOutcome;
import com.arcadiaeditions.catalog.inventory.domain.ConfirmStockReservationOutcome;
import com.arcadiaeditions.catalog.inventory.service.dtos.ConfirmStockReservationInput;
import com.arcadiaeditions.common.BusinessIds;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service implementation for managing [Order].
 */
@ApplicationScoped
@Transactional
@org.jmolecules.architecture.hexagonal.Application
public class OrdersCheckoutServiceImpl implements OrdersCheckoutService {

    private final OrderRepository orderRepository;

    private final OrdersCheckoutServiceMapper ordersCheckoutServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final InventoryService inventoryService;
    private final Clock clock;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public OrdersCheckoutServiceImpl(
            OrderRepository orderRepository,
            OrdersCheckoutServiceMapper ordersCheckoutServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper,
            InventoryService inventoryService,
            Clock clock) {

        this.orderRepository = orderRepository;

        this.ordersCheckoutServiceMapper = ordersCheckoutServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
        this.inventoryService = inventoryService;
        this.clock = clock;
    }

    @Override
    // no rollback on StockUnavailable: the transaction must commit for the AFTER_SUCCESS observers of the event
    @Transactional(dontRollbackOn = StockUnavailableException.class)
    public Order startOrderCheckout(StartOrderCheckoutInput input) {
        log.debug("Request startOrderCheckout: {}", input);

        var orderId = BusinessIds.order();
        var reserveStockInput = new ReserveStockInput().setOrderId(orderId);
        input.getItems()
                .forEach(item -> reserveStockInput.addItems(
                        new ReserveStockItemInput().setSku(item.getSku()).setQuantity(item.getQuantity())));
        var result = inventoryService.reserveStock(reserveStockInput);
        if (result.getOutcome() != ReserveStockOutcome.RESERVED) {
            // nothing persisted; the event carries the generated orderId as correlation id
            var event = eventsMapper.asStockUnavailable(input, result.getUnavailable());
            event.setOrderId(orderId);
            eventPublisher.onStockUnavailable(event);
            throw new StockUnavailableException(event);
        }

        var order = ordersCheckoutServiceMapper.update(new Order(), input);
        order.setOrderId(orderId);
        order.setStatus(OrderStatus.CREATED);
        order.setTotalAmount(input.getItems().stream()
                .map(item -> item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        order.setCreatedAt(Instant.now(clock));
        var saved = orderRepository.save(order);
        eventPublisher.onOrderCreated(eventsMapper.asOrderCreated(saved));
        return saved;
    }

    @Override
    public Order confirmOrder(ConfirmOrderInput input) {

        log.debug("Request confirmOrder: {}", input);

        Order foundOrder = orderRepository
                .findByOrderId(input.getOrderId())
                .orElseThrow(() -> new java.util.NoSuchElementException("Order not found"));
        if (foundOrder.getStatus() == OrderStatus.CONFIRMED) {
            // redelivery: no-op, no event
            return foundOrder;
        }
        if (foundOrder.getStatus() == OrderStatus.CANCELLED) {
            rejectConfirmation(foundOrder, "ORDER_CANCELLED");
            return foundOrder;
        }
        OrderTransitions.ensureCanConfirmOrder(foundOrder);
        var result = inventoryService.confirmStockReservation(
                new ConfirmStockReservationInput().setOrderId(foundOrder.getOrderId()));
        if (result.getOutcome() != ConfirmStockReservationOutcome.CONFIRMED) {
            rejectConfirmation(foundOrder, "STOCK_NOT_HELD");
            return foundOrder;
        }
        foundOrder.setStatus(OrderStatus.CONFIRMED);
        foundOrder.setConfirmedAt(Instant.now(clock));
        var saved = orderRepository.save(foundOrder);
        eventPublisher.onOrderConfirmed(eventsMapper.asOrderConfirmed(saved));
        return saved;
    }

    private void rejectConfirmation(Order order, String reason) {
        var event = eventsMapper.asOrderConfirmationRejected(order);
        event.setReason(reason);
        event.setRejectedAt(Instant.now(clock));
        eventPublisher.onOrderConfirmationRejected(event);
    }

    @Override
    public Order cancelOrder(CancelOrderInput input) {

        log.debug("Request cancelOrder: {}", input);

        Order foundOrder = orderRepository
                .findByOrderId(input.getOrderId())
                .orElseThrow(() -> new java.util.NoSuchElementException("Order not found"));
        if (foundOrder.getStatus() == OrderStatus.CANCELLED) {
            // redelivered StockReleased: no-op, no event
            return foundOrder;
        }
        OrderTransitions.ensureCanCancelOrder(foundOrder);
        ordersCheckoutServiceMapper.update(foundOrder, input);
        foundOrder.setStatus(OrderStatus.CANCELLED);
        foundOrder.setCancelledAt(Instant.now(clock));
        var saved = orderRepository.save(foundOrder);
        // emit events
        eventPublisher.onOrderCancelled(eventsMapper.asOrderCancelled(saved));
        return saved;
    }

    @Override
    public Order getOrder(Long id) {

        log.debug("[CRUD] Request to get Order : {}", id);
        var order = orderRepository.findById(id);
        return order;
    }
}
