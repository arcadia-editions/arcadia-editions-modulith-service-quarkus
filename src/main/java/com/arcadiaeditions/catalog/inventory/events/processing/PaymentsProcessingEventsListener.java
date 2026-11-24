package com.arcadiaeditions.catalog.inventory.events.processing;

import com.arcadiaeditions.catalog.inventory.domain.events.*;
import com.arcadiaeditions.catalog.inventory.events.processing.mappers.PaymentsProcessingEventsListenerMapper;
import com.arcadiaeditions.catalog.inventory.service.*;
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
@org.jmolecules.architecture.layered.InterfaceLayer
public class PaymentsProcessingEventsListener {
    private final InventoryService inventoryService;
    private final PaymentsProcessingEventsListenerMapper mapper;

    @Inject
    public PaymentsProcessingEventsListener(
            InventoryService inventoryService, PaymentsProcessingEventsListenerMapper mapper) {
        this.inventoryService = inventoryService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onPaymentDeclined(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined event) {
        inventoryService.releaseStock(mapper.asReleaseStockInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onPaymentRetryExhausted(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted event) {
        inventoryService.releaseStock(mapper.asReleaseStockInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onPaymentVoided(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentVoided event) {
        inventoryService.releaseStock(mapper.asReleaseStockInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onPaymentVoidFailed(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed event) {
        inventoryService.releaseStock(mapper.asReleaseStockInput(event));
    }
}
