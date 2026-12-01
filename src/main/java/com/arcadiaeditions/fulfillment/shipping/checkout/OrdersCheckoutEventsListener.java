package com.arcadiaeditions.fulfillment.shipping.checkout;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.fulfillment.shipping.*;
import com.arcadiaeditions.fulfillment.shipping.checkout.mappers.OrdersCheckoutEventsListenerMapper;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

/**
 * Internal domain event listeners for OrdersCheckoutZdl.
 *
 * <p>Same contract as Spring Modulith {@code @ApplicationModuleListener}: each listener runs after the publishing
 * transaction commits ({@code AFTER_SUCCESS}; never on rollback; immediately when there is no transaction), off the
 * publishing thread and in its own transaction ({@link AsyncListeners}). A failure is logged and does not undo the
 * publisher's commit: delivery is at-most-once, use an outbox when a listener must not be lost.
 *
 * This class is generated once and can be customized safely.
 */
@ApplicationScoped
public class OrdersCheckoutEventsListener {
    private final AsyncListeners asyncListeners;
    private final FulfillmentShippingService fulfillmentShippingService;
    private final OrdersCheckoutEventsListenerMapper mapper;

    @Inject
    public OrdersCheckoutEventsListener(
            FulfillmentShippingService fulfillmentShippingService,
            OrdersCheckoutEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.fulfillmentShippingService = fulfillmentShippingService;
        this.mapper = mapper;
    }

    public void onOrderConfirmed(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmed event) {
        asyncListeners.run(
                "OrdersCheckoutEventsListener.onOrderConfirmed",
                event,
                () -> fulfillmentShippingService.scheduleFulfillment(mapper.asScheduleFulfillmentInput(event)));
    }

    public void onOrderCancelled(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled event) {
        asyncListeners.run(
                "OrdersCheckoutEventsListener.onOrderCancelled",
                event,
                () -> fulfillmentShippingService.cancelFulfillment(mapper.asCancelFulfillmentInput(event)));
    }
}
