package com.arcadiaeditions.notifications.consumer.events;

import com.arcadiaeditions.notifications.consumer.domain.events.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

@ApplicationScoped
@org.jmolecules.architecture.layered.InfrastructureLayer
public class DefaultEventPublisher implements EventPublisher {

    private final Event<StockUnavailableNotificationSent> stockUnavailableNotificationSent;

    private final Event<OrderCancelledNotificationSent> orderCancelledNotificationSent;

    private final Event<NotificationDeliveryFailed> notificationDeliveryFailed;

    private final Event<OrderConfirmationSent> orderConfirmationSent;

    @Inject
    public DefaultEventPublisher(
            Event<StockUnavailableNotificationSent> stockUnavailableNotificationSent,
            Event<OrderCancelledNotificationSent> orderCancelledNotificationSent,
            Event<NotificationDeliveryFailed> notificationDeliveryFailed,
            Event<OrderConfirmationSent> orderConfirmationSent) {

        this.stockUnavailableNotificationSent = stockUnavailableNotificationSent;

        this.orderCancelledNotificationSent = orderCancelledNotificationSent;

        this.notificationDeliveryFailed = notificationDeliveryFailed;

        this.orderConfirmationSent = orderConfirmationSent;
    }

    @Override
    public void onStockUnavailableNotificationSent(StockUnavailableNotificationSent event) {
        stockUnavailableNotificationSent.fire(event);
    }

    @Override
    public void onOrderCancelledNotificationSent(OrderCancelledNotificationSent event) {
        orderCancelledNotificationSent.fire(event);
    }

    @Override
    public void onNotificationDeliveryFailed(NotificationDeliveryFailed event) {
        notificationDeliveryFailed.fire(event);
    }

    @Override
    public void onOrderConfirmationSent(OrderConfirmationSent event) {
        orderConfirmationSent.fire(event);
    }
}
