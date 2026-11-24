package com.arcadiaeditions.notifications.consumer.events.checkout;

import com.arcadiaeditions.notifications.consumer.domain.events.*;
import com.arcadiaeditions.notifications.consumer.events.checkout.mappers.OrdersCheckoutEventsListenerMapper;
import com.arcadiaeditions.notifications.consumer.service.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Internal domain event listeners for OrdersCheckoutZdl.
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
public class OrdersCheckoutEventsListener {
    private final NotificationsConsumerService notificationsConsumerService;
    private final OrdersCheckoutEventsListenerMapper mapper;

    @Inject
    public OrdersCheckoutEventsListener(
            NotificationsConsumerService notificationsConsumerService, OrdersCheckoutEventsListenerMapper mapper) {
        this.notificationsConsumerService = notificationsConsumerService;
        this.mapper = mapper;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onStockUnavailable(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.StockUnavailable event) {
        notificationsConsumerService.sendStockUnavailableNotification(
                mapper.asSendStockUnavailableNotificationInput(event));
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void onOrderCancelled(
            @Observes(during = TransactionPhase.AFTER_SUCCESS)
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled event) {
        notificationsConsumerService.sendOrderCancelledNotification(
                mapper.asSendOrderCancelledNotificationInput(event));
    }
}
