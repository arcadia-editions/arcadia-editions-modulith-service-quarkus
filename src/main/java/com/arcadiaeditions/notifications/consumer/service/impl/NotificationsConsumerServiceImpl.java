package com.arcadiaeditions.notifications.consumer.service.impl;

import com.arcadiaeditions.notifications.consumer.domain.*;
import com.arcadiaeditions.notifications.consumer.domain.events.*;
import com.arcadiaeditions.notifications.consumer.events.*;
import com.arcadiaeditions.notifications.consumer.repository.jpa.*;
import com.arcadiaeditions.notifications.consumer.service.*;
import com.arcadiaeditions.notifications.consumer.service.dtos.*;
import com.arcadiaeditions.notifications.consumer.service.impl.mappers.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service implementation for managing [Notification].
 */
@ApplicationScoped
@Transactional
@org.jmolecules.architecture.layered.ApplicationLayer
public class NotificationsConsumerServiceImpl implements NotificationsConsumerService {

    private final NotificationRepository notificationRepository;

    private final NotificationsConsumerServiceMapper notificationsConsumerServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public NotificationsConsumerServiceImpl(
            NotificationRepository notificationRepository,
            NotificationsConsumerServiceMapper notificationsConsumerServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.notificationRepository = notificationRepository;

        this.notificationsConsumerServiceMapper = notificationsConsumerServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public Notification sendOrderConfirmation(SendOrderConfirmationInput input) {

        log.debug("Request sendOrderConfirmation: {}", input);

        var notification = notificationsConsumerServiceMapper.update(new Notification(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onOrderConfirmationSent(eventsMapper.asOrderConfirmationSent(notification));
        eventPublisher.onNotificationDeliveryFailed(eventsMapper.asNotificationDeliveryFailed(notification));
        return notification;
    }

    @Override
    public Notification sendStockUnavailableNotification(SendStockUnavailableNotificationInput input) {

        log.debug("Request sendStockUnavailableNotification: {}", input);

        var notification = notificationsConsumerServiceMapper.update(new Notification(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onStockUnavailableNotificationSent(
                eventsMapper.asStockUnavailableNotificationSent(notification));
        eventPublisher.onNotificationDeliveryFailed(eventsMapper.asNotificationDeliveryFailed(notification));
        return notification;
    }

    @Override
    public Notification sendOrderCancelledNotification(SendOrderCancelledNotificationInput input) {

        log.debug("Request sendOrderCancelledNotification: {}", input);

        var notification = notificationsConsumerServiceMapper.update(new Notification(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onOrderCancelledNotificationSent(eventsMapper.asOrderCancelledNotificationSent(notification));
        eventPublisher.onNotificationDeliveryFailed(eventsMapper.asNotificationDeliveryFailed(notification));
        return notification;
    }
}
