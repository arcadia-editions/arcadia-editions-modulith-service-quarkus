package com.arcadiaeditions.catalog.inventory.events.processing;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.catalog.inventory.domain.events.*;
import com.arcadiaeditions.catalog.inventory.events.processing.mappers.PaymentsProcessingEventsListenerMapper;
import com.arcadiaeditions.catalog.inventory.service.*;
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
    private final InventoryService inventoryService;
    private final PaymentsProcessingEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingEventsListener(
            InventoryService inventoryService,
            PaymentsProcessingEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.inventoryService = inventoryService;
        this.mapper = mapper;
    }

    public void onPaymentDeclined(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentDeclined",
                event,
                () -> inventoryService.releaseStock(mapper.asReleaseStockInput(event)));
    }

    public void onPaymentRetryExhausted(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentRetryExhausted",
                event,
                () -> inventoryService.releaseStock(mapper.asReleaseStockInput(event)));
    }

    public void onPaymentVoided(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentVoided event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentVoided",
                event,
                () -> inventoryService.releaseStock(mapper.asReleaseStockInput(event)));
    }

    public void onPaymentVoidFailed(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed event) {
        asyncListeners.run(
                "PaymentsProcessingEventsListener.onPaymentVoidFailed",
                event,
                () -> inventoryService.releaseStock(mapper.asReleaseStockInput(event)));
    }
}
