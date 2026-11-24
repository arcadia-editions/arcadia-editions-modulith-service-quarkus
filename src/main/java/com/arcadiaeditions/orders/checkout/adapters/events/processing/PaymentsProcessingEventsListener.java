package com.arcadiaeditions.orders.checkout.adapters.events.processing;

import com.arcadiaeditions.orders.checkout.adapters.events.processing.mappers.PaymentsProcessingEventsListenerMapper;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Internal domain event listeners for PaymentsProcessingZdl.
 *
 * <p>Same contract as Spring Modulith {@code @ApplicationModuleListener}, minus async: each listener runs after the
 * publishing transaction commits ({@code AFTER_SUCCESS}; never on rollback; immediately when there is no transaction),
 * in its own transaction ({@code REQUIRES_NEW}). A failure does not undo the publisher's commit: delivery is
 * at-most-once, use an outbox when a listener must not be lost.
 *
 * This class is generated once and can be customized safely.
 */
@ApplicationScoped
@org.jmolecules.architecture.hexagonal.PrimaryAdapter
public class PaymentsProcessingEventsListener {
    private final OrdersCheckoutService ordersCheckoutService;
    private final PaymentsProcessingEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingEventsListener(
            OrdersCheckoutService ordersCheckoutService, PaymentsProcessingEventsListenerMapper mapper) {
        this.ordersCheckoutService = ordersCheckoutService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onPaymentAuthorized(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized event) {
        ordersCheckoutService.confirmOrder(mapper.asConfirmOrderInput(event));
    }
}
