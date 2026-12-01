package com.arcadiaeditions.orders.checkout.core.inbound;

import com.arcadiaeditions.orders.checkout.core.domain.events.StockUnavailable;

/**
 * startOrderCheckout outcome StockUnavailable: no Order was persisted. Thrown after the event is emitted; the service
 * method does not roll back on it, so the AFTER_SUCCESS observers of the event still run.
 */
public class StockUnavailableException extends RuntimeException {

    @java.io.Serial
    private static final long serialVersionUID = 1L;

    private final StockUnavailable event;

    public StockUnavailableException(StockUnavailable event) {
        super("Stock unavailable for order " + event.getOrderId());
        this.event = event;
    }

    public StockUnavailable getEvent() {
        return event;
    }
}
