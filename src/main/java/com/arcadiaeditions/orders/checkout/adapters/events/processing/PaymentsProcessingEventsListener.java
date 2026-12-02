package com.arcadiaeditions.orders.checkout.adapters.events.processing;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.orders.checkout.adapters.events.processing.mappers.PaymentsProcessingEventsListenerMapper;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

/**
 * Internal domain event listeners for PaymentsProcessingZdl.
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
public class PaymentsProcessingEventsListener {
    private final AsyncListeners asyncListeners;
    private final OrdersCheckoutService ordersCheckoutService;
    private final PaymentsProcessingEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingEventsListener(
            OrdersCheckoutService ordersCheckoutService,
            PaymentsProcessingEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.ordersCheckoutService = ordersCheckoutService;
        this.mapper = mapper;
    }

    public void onPaymentAuthorized(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentAuthorized",
                event,
                () -> ordersCheckoutService.confirmOrder(mapper.asConfirmOrderInput(event)));
    }
}
