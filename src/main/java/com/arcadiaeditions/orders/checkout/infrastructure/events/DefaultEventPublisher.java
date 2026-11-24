package com.arcadiaeditions.orders.checkout.infrastructure.events;

import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.outbound.events.EventPublisher;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

@ApplicationScoped
@org.jmolecules.architecture.hexagonal.SecondaryAdapter
public class DefaultEventPublisher implements EventPublisher {

    private final Event<OrderConfirmedItem> orderConfirmedItem;

    private final Event<OrderConfirmedShippingAddress> orderConfirmedShippingAddress;

    private final Event<StockUnavailableItem> stockUnavailableItem;

    private final Event<StockUnavailable> stockUnavailable;

    private final Event<OrderConfirmationRejected> orderConfirmationRejected;

    private final Event<OrderConfirmed> orderConfirmed;

    private final Event<OrderCancelled> orderCancelled;

    private final Event<OrderCreated> orderCreated;

    @Inject
    public DefaultEventPublisher(
            Event<OrderConfirmedItem> orderConfirmedItem,
            Event<OrderConfirmedShippingAddress> orderConfirmedShippingAddress,
            Event<StockUnavailableItem> stockUnavailableItem,
            Event<StockUnavailable> stockUnavailable,
            Event<OrderConfirmationRejected> orderConfirmationRejected,
            Event<OrderConfirmed> orderConfirmed,
            Event<OrderCancelled> orderCancelled,
            Event<OrderCreated> orderCreated) {

        this.orderConfirmedItem = orderConfirmedItem;

        this.orderConfirmedShippingAddress = orderConfirmedShippingAddress;

        this.stockUnavailableItem = stockUnavailableItem;

        this.stockUnavailable = stockUnavailable;

        this.orderConfirmationRejected = orderConfirmationRejected;

        this.orderConfirmed = orderConfirmed;

        this.orderCancelled = orderCancelled;

        this.orderCreated = orderCreated;
    }

    @Override
    public void onOrderConfirmedItem(OrderConfirmedItem event) {
        orderConfirmedItem.fire(event);
    }

    @Override
    public void onOrderConfirmedShippingAddress(OrderConfirmedShippingAddress event) {
        orderConfirmedShippingAddress.fire(event);
    }

    @Override
    public void onStockUnavailableItem(StockUnavailableItem event) {
        stockUnavailableItem.fire(event);
    }

    @Override
    public void onStockUnavailable(StockUnavailable event) {
        stockUnavailable.fire(event);
    }

    @Override
    public void onOrderConfirmationRejected(OrderConfirmationRejected event) {
        orderConfirmationRejected.fire(event);
    }

    @Override
    public void onOrderConfirmed(OrderConfirmed event) {
        orderConfirmed.fire(event);
    }

    @Override
    public void onOrderCancelled(OrderCancelled event) {
        orderCancelled.fire(event);
    }

    @Override
    public void onOrderCreated(OrderCreated event) {
        orderCreated.fire(event);
    }
}
