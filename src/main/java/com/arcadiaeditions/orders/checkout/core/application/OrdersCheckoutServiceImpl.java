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
    public Order startOrderCheckout(StartOrderCheckoutInput input) {
        log.debug("Request startOrderCheckout: {}", input);

        var orderId = BusinessIds.order();
        var reserveStockInput = new ReserveStockInput().setOrderId(orderId);
        input.getItems()
                .forEach(item -> reserveStockInput.addItems(
                        new ReserveStockItemInput().setSku(item.getSku()).setQuantity(item.getQuantity())));
        var result = inventoryService.reserveStock(reserveStockInput);
        if (result.getOutcome() != ReserveStockOutcome.RESERVED) {
            // TODO T-18: StockUnavailable branch (409, nothing persisted, StockUnavailable event)
            throw new UnsupportedOperationException("Stock unavailable branch not implemented yet (T-18)");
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
        // TODO: call CatalogInventoryZdl InventoryService.confirmStockReservation(ConfirmStockReservationInput) ->
        // ConfirmStockReservationResult
        //       then emit one of: StockReservationConfirmed

        log.debug("Request confirmOrder: {}", input);

        // TODO CUSTOM_REQUIRED: load the Order this transition applies to, e.g. by a correlation key in the input
        Order foundOrder = java.util.List.<Order>of().stream()
                .findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("Order not found"));
        OrderTransitions.ensureCanConfirmOrder(foundOrder);
        ordersCheckoutServiceMapper.update(foundOrder, input);
        foundOrder.setStatus(OrderStatus.CONFIRMED);
        var saved = orderRepository.save(foundOrder);
        // emit events
        eventPublisher.onOrderConfirmed(eventsMapper.asOrderConfirmed(saved));
        eventPublisher.onOrderConfirmationRejected(eventsMapper.asOrderConfirmationRejected(saved));
        return saved;
    }

    @Override
    public Order cancelOrder(CancelOrderInput input) {

        log.debug("Request cancelOrder: {}", input);

        // TODO CUSTOM_REQUIRED: load the Order this transition applies to, e.g. by a correlation key in the input
        Order foundOrder = java.util.List.<Order>of().stream()
                .findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("Order not found"));
        OrderTransitions.ensureCanCancelOrder(foundOrder);
        ordersCheckoutServiceMapper.update(foundOrder, input);
        foundOrder.setStatus(OrderStatus.CANCELLED);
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
