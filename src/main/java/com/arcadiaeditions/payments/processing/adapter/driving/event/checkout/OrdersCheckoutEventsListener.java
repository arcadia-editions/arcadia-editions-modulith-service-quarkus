package com.arcadiaeditions.payments.processing.adapter.driving.event.checkout;

import com.arcadiaeditions.payments.processing.adapter.driving.event.checkout.mapper.OrdersCheckoutEventsListenerMapper;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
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
@org.jmolecules.architecture.hexagonal.PrimaryAdapter
public class OrdersCheckoutEventsListener {
    private final PaymentsProcessingService paymentsProcessingService;
    private final OrdersCheckoutEventsListenerMapper mapper;

    @Inject
    public OrdersCheckoutEventsListener(
            PaymentsProcessingService paymentsProcessingService, OrdersCheckoutEventsListenerMapper mapper) {
        this.paymentsProcessingService = paymentsProcessingService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onOrderCreated(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCreated event) {
        paymentsProcessingService.authorizePayment(mapper.asAuthorizePaymentInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onOrderConfirmationRejected(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmationRejected event) {
        paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(event));
    }
}
