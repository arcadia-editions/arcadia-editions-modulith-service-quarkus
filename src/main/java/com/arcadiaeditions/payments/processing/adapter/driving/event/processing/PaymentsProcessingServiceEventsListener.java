package com.arcadiaeditions.payments.processing.adapter.driving.event.processing;

import com.arcadiaeditions.payments.processing.adapter.driving.event.processing.mapper.PaymentsProcessingServiceEventsListenerMapper;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Internal domain event listeners for PaymentsProcessingService.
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
public class PaymentsProcessingServiceEventsListener {
    private final PaymentsProcessingService paymentsProcessingService;
    private final PaymentsProcessingServiceEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingServiceEventsListener(
            PaymentsProcessingService paymentsProcessingService, PaymentsProcessingServiceEventsListenerMapper mapper) {
        this.paymentsProcessingService = paymentsProcessingService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void reauthorizePayment(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentRetried event) {
        paymentsProcessingService.reauthorizePayment(mapper.asReauthorizePaymentInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void retryPayment(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentFailed event) {
        paymentsProcessingService.retryPayment(mapper.asRetryPaymentInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void voidPayment(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentCaptureFailed event) {
        paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(event));
    }
}
