package com.arcadiaeditions.orders.checkout.adapters.events.inventory;

import com.arcadiaeditions.orders.checkout.adapters.events.inventory.mappers.CatalogInventoryEventsListenerMapper;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Internal domain event listeners for CatalogInventoryZdl.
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
public class CatalogInventoryEventsListener {
    private final OrdersCheckoutService ordersCheckoutService;
    private final CatalogInventoryEventsListenerMapper mapper;

    @Inject
    public CatalogInventoryEventsListener(
            OrdersCheckoutService ordersCheckoutService, CatalogInventoryEventsListenerMapper mapper) {
        this.ordersCheckoutService = ordersCheckoutService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onStockReleased(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.catalog.inventory.domain.events.StockReleased event) {
        ordersCheckoutService.cancelOrder(mapper.asCancelOrderInput(event));
    }
}
