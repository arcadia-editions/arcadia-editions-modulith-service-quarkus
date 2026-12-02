package com.arcadiaeditions.fulfillment.shipping.processing;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.fulfillment.shipping.*;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import com.arcadiaeditions.fulfillment.shipping.processing.mappers.PaymentsProcessingEventsListenerMapper;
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
public class PaymentsProcessingEventsListener {
    private final AsyncListeners asyncListeners;
    private final FulfillmentShippingService fulfillmentShippingService;
    private final PaymentsProcessingEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingEventsListener(
            FulfillmentShippingService fulfillmentShippingService,
            PaymentsProcessingEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.fulfillmentShippingService = fulfillmentShippingService;
        this.mapper = mapper;
    }

    public void onPaymentCaptured(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentCaptured",
                event,
                () -> fulfillmentShippingService.recordPaymentCaptured(mapper.asRecordPaymentCapturedInput(event)));
    }
}
