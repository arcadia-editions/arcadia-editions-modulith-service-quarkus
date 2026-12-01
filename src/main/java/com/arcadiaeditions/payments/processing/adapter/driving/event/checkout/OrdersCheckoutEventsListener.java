package com.arcadiaeditions.payments.processing.adapter.driving.event.checkout;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.payments.processing.adapter.driving.event.checkout.mapper.OrdersCheckoutEventsListenerMapper;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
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
@org.jmolecules.architecture.hexagonal.PrimaryAdapter
public class OrdersCheckoutEventsListener {
    private final AsyncListeners asyncListeners;
    private final PaymentsProcessingService paymentsProcessingService;
    private final OrdersCheckoutEventsListenerMapper mapper;

    @Inject
    public OrdersCheckoutEventsListener(
            PaymentsProcessingService paymentsProcessingService,
            OrdersCheckoutEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.paymentsProcessingService = paymentsProcessingService;
        this.mapper = mapper;
    }

    public void onOrderCreated(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCreated event) {
        asyncListeners.run(
                "OrdersCheckoutEventsListener.onOrderCreated",
                event,
                () -> paymentsProcessingService.authorizePayment(mapper.asAuthorizePaymentInput(event)));
    }

    public void onOrderConfirmationRejected(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmationRejected event) {
        asyncListeners.run(
                "OrdersCheckoutEventsListener.onOrderConfirmationRejected",
                event,
                () -> paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(event)));
    }
}
