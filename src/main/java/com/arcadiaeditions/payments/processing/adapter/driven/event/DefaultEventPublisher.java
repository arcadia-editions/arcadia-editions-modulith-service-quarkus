package com.arcadiaeditions.payments.processing.adapter.driven.event;

import com.arcadiaeditions.payments.processing.application.port.driven.event.EventPublisher;
import com.arcadiaeditions.payments.processing.domain.event.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

@ApplicationScoped
@org.jmolecules.architecture.hexagonal.SecondaryAdapter
public class DefaultEventPublisher implements EventPublisher {

    private final Event<PaymentFailed> paymentFailed;

    private final Event<PaymentAuthorized> paymentAuthorized;

    private final Event<PaymentRetried> paymentRetried;

    private final Event<PaymentRetryExhausted> paymentRetryExhausted;

    private final Event<PaymentDeclined> paymentDeclined;

    private final Event<PaymentCaptureFailed> paymentCaptureFailed;

    private final Event<PaymentCaptured> paymentCaptured;

    private final Event<PaymentVoided> paymentVoided;

    private final Event<PaymentVoidFailed> paymentVoidFailed;

    @Inject
    public DefaultEventPublisher(
            Event<PaymentFailed> paymentFailed,
            Event<PaymentAuthorized> paymentAuthorized,
            Event<PaymentRetried> paymentRetried,
            Event<PaymentRetryExhausted> paymentRetryExhausted,
            Event<PaymentDeclined> paymentDeclined,
            Event<PaymentCaptureFailed> paymentCaptureFailed,
            Event<PaymentCaptured> paymentCaptured,
            Event<PaymentVoided> paymentVoided,
            Event<PaymentVoidFailed> paymentVoidFailed) {

        this.paymentFailed = paymentFailed;

        this.paymentAuthorized = paymentAuthorized;

        this.paymentRetried = paymentRetried;

        this.paymentRetryExhausted = paymentRetryExhausted;

        this.paymentDeclined = paymentDeclined;

        this.paymentCaptureFailed = paymentCaptureFailed;

        this.paymentCaptured = paymentCaptured;

        this.paymentVoided = paymentVoided;

        this.paymentVoidFailed = paymentVoidFailed;
    }

    @Override
    public void onPaymentFailed(PaymentFailed event) {
        paymentFailed.fire(event);
    }

    @Override
    public void onPaymentAuthorized(PaymentAuthorized event) {
        paymentAuthorized.fire(event);
    }

    @Override
    public void onPaymentRetried(PaymentRetried event) {
        paymentRetried.fire(event);
    }

    @Override
    public void onPaymentRetryExhausted(PaymentRetryExhausted event) {
        paymentRetryExhausted.fire(event);
    }

    @Override
    public void onPaymentDeclined(PaymentDeclined event) {
        paymentDeclined.fire(event);
    }

    @Override
    public void onPaymentCaptureFailed(PaymentCaptureFailed event) {
        paymentCaptureFailed.fire(event);
    }

    @Override
    public void onPaymentCaptured(PaymentCaptured event) {
        paymentCaptured.fire(event);
    }

    @Override
    public void onPaymentVoided(PaymentVoided event) {
        paymentVoided.fire(event);
    }

    @Override
    public void onPaymentVoidFailed(PaymentVoidFailed event) {
        paymentVoidFailed.fire(event);
    }
}
