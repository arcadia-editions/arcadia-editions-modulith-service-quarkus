package com.arcadiaeditions.orders.checkout.adapters.events.inventory;

import com.arcadiaeditions.common.AsyncListeners;
import com.arcadiaeditions.orders.checkout.adapters.events.inventory.mappers.CatalogInventoryEventsListenerMapper;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

/**
 * Internal domain event listeners for CatalogInventoryZdl.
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
public class CatalogInventoryEventsListener {
    private final AsyncListeners asyncListeners;
    private final OrdersCheckoutService ordersCheckoutService;
    private final CatalogInventoryEventsListenerMapper mapper;

    @Inject
    public CatalogInventoryEventsListener(
            OrdersCheckoutService ordersCheckoutService,
            CatalogInventoryEventsListenerMapper mapper,
            AsyncListeners asyncListeners) {
        this.asyncListeners = asyncListeners;
        this.ordersCheckoutService = ordersCheckoutService;
        this.mapper = mapper;
    }

    public void onStockReleased(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.catalog.inventory.domain.events.StockReleased event) {
        asyncListeners.run(
                "CatalogInventoryEventsListener.onStockReleased",
                event,
                () -> ordersCheckoutService.cancelOrder(mapper.asCancelOrderInput(event)));
    }
}
