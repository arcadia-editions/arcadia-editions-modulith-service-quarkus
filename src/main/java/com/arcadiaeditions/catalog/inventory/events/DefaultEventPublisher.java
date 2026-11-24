package com.arcadiaeditions.catalog.inventory.events;

import com.arcadiaeditions.catalog.inventory.domain.events.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

@ApplicationScoped
@org.jmolecules.architecture.layered.InfrastructureLayer
public class DefaultEventPublisher implements EventPublisher {

    private final Event<StockAdjusted> stockAdjusted;

    private final Event<StockReservationConfirmed> stockReservationConfirmed;

    private final Event<StockReleased> stockReleased;

    private final Event<StockReservationConfirmedItem> stockReservationConfirmedItem;

    private final Event<StockReceived> stockReceived;

    private final Event<StockReleasedItem> stockReleasedItem;

    @Inject
    public DefaultEventPublisher(
            Event<StockAdjusted> stockAdjusted,
            Event<StockReservationConfirmed> stockReservationConfirmed,
            Event<StockReleased> stockReleased,
            Event<StockReservationConfirmedItem> stockReservationConfirmedItem,
            Event<StockReceived> stockReceived,
            Event<StockReleasedItem> stockReleasedItem) {

        this.stockAdjusted = stockAdjusted;

        this.stockReservationConfirmed = stockReservationConfirmed;

        this.stockReleased = stockReleased;

        this.stockReservationConfirmedItem = stockReservationConfirmedItem;

        this.stockReceived = stockReceived;

        this.stockReleasedItem = stockReleasedItem;
    }

    @Override
    public void onStockAdjusted(StockAdjusted event) {
        stockAdjusted.fire(event);
    }

    @Override
    public void onStockReservationConfirmed(StockReservationConfirmed event) {
        stockReservationConfirmed.fire(event);
    }

    @Override
    public void onStockReleased(StockReleased event) {
        stockReleased.fire(event);
    }

    @Override
    public void onStockReservationConfirmedItem(StockReservationConfirmedItem event) {
        stockReservationConfirmedItem.fire(event);
    }

    @Override
    public void onStockReceived(StockReceived event) {
        stockReceived.fire(event);
    }

    @Override
    public void onStockReleasedItem(StockReleasedItem event) {
        stockReleasedItem.fire(event);
    }
}
