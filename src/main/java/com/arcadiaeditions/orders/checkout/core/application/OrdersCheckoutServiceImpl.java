package com.arcadiaeditions.orders.checkout.core.application;

import com.arcadiaeditions.orders.checkout.core.application.mappers.*;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import com.arcadiaeditions.orders.checkout.core.outbound.events.*;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.*;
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

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public OrdersCheckoutServiceImpl(
            OrderRepository orderRepository,
            OrdersCheckoutServiceMapper ordersCheckoutServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.orderRepository = orderRepository;

        this.ordersCheckoutServiceMapper = ordersCheckoutServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public Order startOrderCheckout(StartOrderCheckoutInput input) {
        // TODO: call CatalogInventoryZdl InventoryService.reserveStock(ReserveStockInput) -> ReserveStockResult

        log.debug("Request startOrderCheckout: {}", input);

        var order = ordersCheckoutServiceMapper.update(new Order(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onOrderCreated(eventsMapper.asOrderCreated(order));
        eventPublisher.onStockUnavailable(eventsMapper.asStockUnavailable(order));
        return order;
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
