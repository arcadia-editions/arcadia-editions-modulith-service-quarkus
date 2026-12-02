package com.arcadiaeditions.payments.processing.adapter.driving.event.processing;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.payments.processing.adapter.driving.event.processing.mapper.PaymentsProcessingServiceEventsListenerMapper;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

/**
 * Internal domain event listeners for PaymentsProcessingService.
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
public class PaymentsProcessingServiceEventsListener {
    private final AsyncListeners asyncListeners;
    private final PaymentsProcessingService paymentsProcessingService;
    private final PaymentsProcessingServiceEventsListenerMapper mapper;
    private final PaymentRetryBackoff retryBackoff;

    @Inject
    public PaymentsProcessingServiceEventsListener(
            PaymentsProcessingService paymentsProcessingService,
            PaymentsProcessingServiceEventsListenerMapper mapper,
            AsyncListeners asyncListeners,
            PaymentRetryBackoff retryBackoff) {
        this.asyncListeners = asyncListeners;
        this.paymentsProcessingService = paymentsProcessingService;
        this.mapper = mapper;
        this.retryBackoff = retryBackoff;
    }

    /**
     * Waits the backoff before the next attempt (PaymentRetried.attemptCount + 1) on a timer, holding no thread, then
     * reauthorizes like every other listener (own transaction, off the timer thread).
     */
    public void reauthorizePayment(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentRetried event) {
        var nextAttempt = event.getAttemptCount() == null ? 2 : event.getAttemptCount() + 1;
        retryBackoff.schedule(
                nextAttempt,
                () -> asyncListeners.run(
                        "PaymentsProcessingServiceEventsListener.reauthorizePayment",
                        event,
                        () -> paymentsProcessingService.reauthorizePayment(mapper.asReauthorizePaymentInput(event))));
    }

    public void retryPayment(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentFailed event) {
        asyncListeners.run(
                "PaymentsProcessingServiceEventsListener.retryPayment",
                event,
                () -> paymentsProcessingService.retryPayment(mapper.asRetryPaymentInput(event)));
    }

    public void voidPayment(@Observes(during = TransactionPhase.AFTER_SUCCESS) PaymentCaptureFailed event) {
        asyncListeners.run(
                "PaymentsProcessingServiceEventsListener.voidPayment",
                event,
                () -> paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(event)));
    }
}
