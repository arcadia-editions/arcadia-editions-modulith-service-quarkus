package com.arcadiaeditions.orders.checkout.core.inbound;

import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import java.math.*;
import java.time.*;
import java.util.*;

/**
 * Inbound service port for managing [Order].
 */
@org.jmolecules.architecture.hexagonal.PrimaryPort
public interface OrdersCheckoutService {

    /**
     * Persists the Order only on OrderCreated; StockUnavailable answers 409 and persists nothing (P-03 A).
     *
     * With Events: [[OrderCreated, StockUnavailable]].
     *
     */
    public Order startOrderCheckout(StartOrderCheckoutInput input);

    /**
     * No-op on CONFIRMED (redelivery). On CANCELLED, or when the stock is no longer
     * held (NOT_HELD), the Order is not confirmed and OrderConfirmationRejected asks payments to void.
     *
     * With Events: [[OrderConfirmed, OrderConfirmationRejected]].
     *
     */
    public Order confirmOrder(ConfirmOrderInput input);

    /**
     * No-op, no event, on CANCELLED (redelivered StockReleased).
     *
     * With Events: [OrderCancelled].
     *
     */
    public Order cancelOrder(CancelOrderInput input);

    /**
     *
     *
     */
    public Order getOrder(Long id);
}
