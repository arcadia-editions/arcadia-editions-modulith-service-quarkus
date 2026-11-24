package com.arcadiaeditions.fulfillment.shipping.checkout;

import com.arcadiaeditions.fulfillment.shipping.*;
import com.arcadiaeditions.fulfillment.shipping.checkout.mappers.OrdersCheckoutEventsListenerMapper;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Internal domain event listeners for OrdersCheckoutZdl.
 *
 * <p>Same contract as Spring Modulith {@code @ApplicationModuleListener}, minus async: each listener runs after the
 * publishing transaction commits ({@code AFTER_SUCCESS}; never on rollback; immediately when there is no transaction),
 * in its own transaction ({@code REQUIRES_NEW}). A failure does not undo the publisher's commit: delivery is
 * at-most-once, use an outbox when a listener must not be lost.
 *
 * This class is generated once and can be customized safely.
 */
@ApplicationScoped
public class OrdersCheckoutEventsListener {
    private final FulfillmentShippingService fulfillmentShippingService;
    private final OrdersCheckoutEventsListenerMapper mapper;

    @Inject
    public OrdersCheckoutEventsListener(
            FulfillmentShippingService fulfillmentShippingService, OrdersCheckoutEventsListenerMapper mapper) {
        this.fulfillmentShippingService = fulfillmentShippingService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onOrderConfirmed(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmed event) {
        fulfillmentShippingService.scheduleFulfillment(mapper.asScheduleFulfillmentInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onOrderCancelled(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled event) {
        fulfillmentShippingService.cancelFulfillment(mapper.asCancelFulfillmentInput(event));
    }
}
