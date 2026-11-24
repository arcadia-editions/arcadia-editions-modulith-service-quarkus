package com.arcadiaeditions.payments.processing.adapter.driving.event.shipping;

import com.arcadiaeditions.payments.processing.adapter.driving.event.shipping.mapper.FulfillmentShippingEventsListenerMapper;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Internal domain event listeners for FulfillmentShippingZdl.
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
public class FulfillmentShippingEventsListener {
    private final PaymentsProcessingService paymentsProcessingService;
    private final FulfillmentShippingEventsListenerMapper mapper;

    @Inject
    public FulfillmentShippingEventsListener(
            PaymentsProcessingService paymentsProcessingService, FulfillmentShippingEventsListenerMapper mapper) {
        this.paymentsProcessingService = paymentsProcessingService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onFulfillmentScheduled(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentScheduled event) {
        paymentsProcessingService.capturePayment(mapper.asCapturePaymentInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onFulfillmentFailed(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentFailed event) {
        paymentsProcessingService.voidPayment(mapper.asVoidPaymentInput(event));
    }
}
