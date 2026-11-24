package com.arcadiaeditions.payments.processing.adapter.driven.event;

import com.arcadiaeditions.payments.processing.application.port.driven.event.EventPublisher;
import com.arcadiaeditions.payments.processing.domain.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
import java.util.ArrayList;
import java.util.List;

public class InMemoryEventPublisher implements EventPublisher {

    private final List<Object> events = new ArrayList<>();

    public List<Object> getEvents() {
        return events;
    }

    @Override
    public void onPaymentFailed(PaymentFailed event) {
        events.add(event);
    }

    @Override
    public void onPaymentAuthorized(PaymentAuthorized event) {
        events.add(event);
    }

    @Override
    public void onPaymentRetried(PaymentRetried event) {
        events.add(event);
    }

    @Override
    public void onPaymentRetryExhausted(PaymentRetryExhausted event) {
        events.add(event);
    }

    @Override
    public void onPaymentDeclined(PaymentDeclined event) {
        events.add(event);
    }

    @Override
    public void onPaymentCaptureFailed(PaymentCaptureFailed event) {
        events.add(event);
    }

    @Override
    public void onPaymentCaptured(PaymentCaptured event) {
        events.add(event);
    }

    @Override
    public void onPaymentVoided(PaymentVoided event) {
        events.add(event);
    }

    @Override
    public void onPaymentVoidFailed(PaymentVoidFailed event) {
        events.add(event);
    }
}
