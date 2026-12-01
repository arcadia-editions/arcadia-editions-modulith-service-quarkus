package com.arcadiaeditions.notifications.consumer.events.processing;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.notifications.consumer.domain.events.*;
import com.arcadiaeditions.notifications.consumer.events.processing.mappers.PaymentsProcessingEventsListenerMapper;
import com.arcadiaeditions.notifications.consumer.service.*;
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
@org.jmolecules.architecture.layered.InterfaceLayer
public class PaymentsProcessingEventsListener {
    private final AsyncListeners asyncListeners;
    private final NotificationsConsumerService notificationsConsumerService;
    private final PaymentsProcessingEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingEventsListener(
            NotificationsConsumerService notificationsConsumerService,
            PaymentsProcessingEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.notificationsConsumerService = notificationsConsumerService;
        this.mapper = mapper;
    }

    public void onPaymentCaptured(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentCaptured",
                event,
                () -> notificationsConsumerService.sendOrderConfirmation(mapper.asSendOrderConfirmationInput(event)));
    }
}
