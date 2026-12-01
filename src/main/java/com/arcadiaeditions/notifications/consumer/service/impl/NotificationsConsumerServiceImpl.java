package com.arcadiaeditions.notifications.consumer.service.impl;

import com.arcadiaeditions.common.BusinessIds;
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

    private final NotificationSender notificationSender;

    private final Clock clock;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public NotificationsConsumerServiceImpl(
            NotificationRepository notificationRepository,
            NotificationsConsumerServiceMapper notificationsConsumerServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper,
            NotificationSender notificationSender,
            Clock clock) {

        this.notificationRepository = notificationRepository;

        this.notificationsConsumerServiceMapper = notificationsConsumerServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
        this.notificationSender = notificationSender;
        this.clock = clock;
    }

    @Override
    public Notification sendOrderConfirmation(SendOrderConfirmationInput input) {

        log.debug("Request sendOrderConfirmation: {}", input);

        // idempotent by orderId and type: a redelivered PaymentCaptured changes nothing and emits nothing
        var existing =
                notificationRepository.findByOrderIdAndType(input.getOrderId(), NotificationType.ORDER_CONFIRMATION);
        if (existing.isPresent()) {
            log.debug(
                    "sendOrderConfirmation: order {} already has a confirmation ({})",
                    input.getOrderId(),
                    existing.get().getStatus());
            return existing.get();
        }

        var notification = notificationsConsumerServiceMapper.update(new Notification(), input);
        notification.setNotificationId(BusinessIds.notification());
        notification.setType(NotificationType.ORDER_CONFIRMATION);
        notification.setChannel(NotificationChannel.EMAIL);
        notification.setRecipient(input.getCustomerEmail());
        notification.setSubject("Order confirmed");
        notification.setBody("Your order " + input.getOrderId() + " is confirmed.");
        notification.setStatus(NotificationStatus.PENDING);
        notification.setCreatedAt(Instant.now(clock));

        var result = notificationSender.send(new NotificationSender.NotificationMessage(
                notification.getNotificationId(),
                notification.getType(),
                notification.getChannel(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getBody()));

        if (!result.delivered()) {
            return failDelivery(notification, result.reason());
        }
        notification.setStatus(NotificationStatus.SENT);
        notification.setSentAt(Instant.now(clock));
        notification = notificationRepository.save(notification);
        eventPublisher.onOrderConfirmationSent(eventsMapper.asOrderConfirmationSent(notification));
        return notification;
    }

    @Override
    public Notification sendStockUnavailableNotification(SendStockUnavailableNotificationInput input) {

        log.debug("Request sendStockUnavailableNotification: {}", input);

        // idempotent by orderId and type: a redelivered StockUnavailable changes nothing and emits nothing
        var existing =
                notificationRepository.findByOrderIdAndType(input.getOrderId(), NotificationType.STOCK_UNAVAILABLE);
        if (existing.isPresent()) {
            log.debug(
                    "sendStockUnavailableNotification: order {} already has a notification ({})",
                    input.getOrderId(),
                    existing.get().getStatus());
            return existing.get();
        }

        var skus = input.getUnavailableItems().stream()
                .map(StockUnavailableItemInput::getSku)
                .toList();
        var notification = notificationsConsumerServiceMapper.update(new Notification(), input);
        notification.setNotificationId(BusinessIds.notification());
        notification.setType(NotificationType.STOCK_UNAVAILABLE);
        notification.setChannel(NotificationChannel.EMAIL);
        notification.setRecipient(input.getCustomerEmail());
        notification.setSkus(new ArrayList<>(skus));
        notification.setSubject("Items unavailable");
        notification.setBody("Your order " + input.getOrderId() + " could not be placed: "
                + String.join(", ", skus) + " out of stock.");
        notification.setStatus(NotificationStatus.PENDING);
        notification.setCreatedAt(Instant.now(clock));

        var result = notificationSender.send(new NotificationSender.NotificationMessage(
                notification.getNotificationId(),
                notification.getType(),
                notification.getChannel(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getBody()));

        if (!result.delivered()) {
            return failDelivery(notification, result.reason());
        }
        notification.setStatus(NotificationStatus.SENT);
        notification.setSentAt(Instant.now(clock));
        notification = notificationRepository.save(notification);
        eventPublisher.onStockUnavailableNotificationSent(
                eventsMapper.asStockUnavailableNotificationSent(notification));
        return notification;
    }

    @Override
    public Notification sendOrderCancelledNotification(SendOrderCancelledNotificationInput input) {

        log.debug("Request sendOrderCancelledNotification: {}", input);

        // idempotent by orderId and type: a redelivered OrderCancelled changes nothing and emits nothing
        var existing =
                notificationRepository.findByOrderIdAndType(input.getOrderId(), NotificationType.ORDER_CANCELLED);
        if (existing.isPresent()) {
            log.debug(
                    "sendOrderCancelledNotification: order {} already has a notification ({})",
                    input.getOrderId(),
                    existing.get().getStatus());
            return existing.get();
        }

        var body = "Your order " + input.getOrderId() + " was cancelled: " + input.getReason() + ".";
        if ("PAYMENT_VOID_FAILED".equals(input.getReason())) {
            body += " The payment hold may still show on your statement until it is released.";
        }
        var notification = notificationsConsumerServiceMapper.update(new Notification(), input);
        notification.setNotificationId(BusinessIds.notification());
        notification.setType(NotificationType.ORDER_CANCELLED);
        notification.setChannel(NotificationChannel.EMAIL);
        notification.setRecipient(input.getCustomerEmail());
        notification.setSubject("Order cancelled");
        notification.setBody(body);
        notification.setStatus(NotificationStatus.PENDING);
        notification.setCreatedAt(Instant.now(clock));

        var result = notificationSender.send(new NotificationSender.NotificationMessage(
                notification.getNotificationId(),
                notification.getType(),
                notification.getChannel(),
                notification.getRecipient(),
                notification.getSubject(),
                notification.getBody()));

        if (!result.delivered()) {
            return failDelivery(notification, result.reason());
        }
        notification.setStatus(NotificationStatus.SENT);
        notification.setSentAt(Instant.now(clock));
        notification = notificationRepository.save(notification);
        // the reason is not stored on Notification: it comes from the input
        var event = eventsMapper.asOrderCancelledNotificationSent(notification);
        event.setReason(input.getReason());
        eventPublisher.onOrderCancelledNotificationSent(event);
        return notification;
    }

    /** The sender failed: Notification FAILED with failureReason, one NotificationDeliveryFailed with the type. */
    private Notification failDelivery(Notification notification, String reason) {
        notification.setStatus(NotificationStatus.FAILED);
        notification.setFailedAt(Instant.now(clock));
        notification.setFailureReason(reason);
        notification = notificationRepository.save(notification);
        eventPublisher.onNotificationDeliveryFailed(eventsMapper.asNotificationDeliveryFailed(notification));
        return notification;
    }
}
