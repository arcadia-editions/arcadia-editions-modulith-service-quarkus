package com.arcadiaeditions.notifications.consumer.service.impl;

import com.arcadiaeditions.notifications.consumer.config.*;
import com.arcadiaeditions.notifications.consumer.domain.*;
import com.arcadiaeditions.notifications.consumer.repository.jpa.*;
import com.arcadiaeditions.notifications.consumer.repository.jpa.inmemory.*;
import com.arcadiaeditions.notifications.consumer.service.*;
import com.arcadiaeditions.notifications.consumer.service.dtos.*;
import com.arcadiaeditions.notifications.consumer.service.impl.mappers.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for NotificationsConsumerService.
 */
public class NotificationsConsumerServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final NotificationsConsumerService notificationsConsumerService = context.notificationsConsumerService();

    final NotificationRepositoryInMemory notificationRepository = context.notificationRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    static SendOrderConfirmationInput confirmationInput(String orderId, String customerId, String customerEmail) {
        return new SendOrderConfirmationInput()
                .setOrderId(orderId)
                .setCustomerId(customerId)
                .setCustomerEmail(customerEmail);
    }

    @Test
    void sendOrderConfirmationTest() {
        // ORD-006 (data.sql): no Notification yet; PaymentCaptured delivered, deliverable recipient -> sent
        var before = notificationRepository.findAll().size();
        var notification = notificationsConsumerService.sendOrderConfirmation(
                confirmationInput("ORD-006", "CUST-006", "customer006@example.com"));

        org.junit.jupiter.api.Assertions.assertEquals(before + 1, notificationRepository.findAll().size());
        var not001 = notificationRepository.findById(1L);
        org.junit.jupiter.api.Assertions.assertNotNull(not001);
        org.junit.jupiter.api.Assertions.assertEquals("NOT-001", not001.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-001", not001.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-001", not001.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationType.ORDER_CONFIRMATION, not001.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, not001.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, not001.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("Order confirmed", not001.getSubject());
        org.junit.jupiter.api.Assertions.assertEquals("Your order ORD-001 is confirmed.", not001.getBody());
        org.junit.jupiter.api.Assertions.assertEquals("customer@example.com", not001.getRecipient());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-09-26T13:06:40Z"), not001.getCreatedAt());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-09-26T13:07:00Z"), not001.getSentAt());
        org.junit.jupiter.api.Assertions.assertNull(not001.getFailedAt());
        org.junit.jupiter.api.Assertions.assertNull(not001.getFailureReason());

        var saved = notificationRepository.findAll().stream()
                .filter(n -> "ORD-006".equals(n.getOrderId()))
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), notification);
        org.junit.jupiter.api.Assertions.assertNotNull(notification.getId());
        org.junit.jupiter.api.Assertions.assertTrue(notification.getNotificationId().startsWith("NOT-"));
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationType.ORDER_CONFIRMATION, notification.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, notification.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-006", notification.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("customer006@example.com", notification.getRecipient());
        org.junit.jupiter.api.Assertions.assertNotNull(notification.getSubject());
        org.junit.jupiter.api.Assertions.assertTrue(notification.getBody().contains("ORD-006"));
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), notification.getCreatedAt());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), notification.getSentAt());
        org.junit.jupiter.api.Assertions.assertNull(notification.getFailedAt());
        org.junit.jupiter.api.Assertions.assertNull(notification.getFailureReason());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.notifications.consumer.domain.events.OrderConfirmationSent) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(notification.getNotificationId(), event.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-006", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-006", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, event.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("customer006@example.com", event.getRecipient());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getSentAt());
    }

    @Test
    void sendOrderConfirmationRedeliveryIsNoOpTest() {
        // ORD-001 (data/jpa/Notification/1.json): ORDER_CONFIRMATION NOT-001 already SENT; PaymentCaptured redelivered
        var before = notificationRepository.findAll().size();

        var notification = notificationsConsumerService.sendOrderConfirmation(
                confirmationInput("ORD-001", "CUST-001", "customer@example.com"));

        org.junit.jupiter.api.Assertions.assertEquals(before, notificationRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertEquals("NOT-001", notification.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-09-26T13:07:00Z"), notification.getSentAt());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void sendOrderConfirmationIdempotencyIsPerTypeTest() {
        // ORD-013 has an ORDER_CANCELLED notification (NOT-002), not a confirmation: the key is orderId AND type
        var notification = notificationsConsumerService.sendOrderConfirmation(
                confirmationInput("ORD-013", "CUST-013", "customer013@example.com"));

        org.junit.jupiter.api.Assertions.assertNotEquals("NOT-002", notification.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationType.ORDER_CONFIRMATION, notification.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, context.eventPublisher().getEvents().size());
    }

    @Test
    void standInNotificationSenderTest() {
        // data.sql assumptions: a recipient ending in @fail.invalid fails (mailbox_unavailable), any other is delivered
        var sender = new com.arcadiaeditions.notifications.consumer.sender.StandInNotificationSender();
        var failed = sender.send(new NotificationSender.NotificationMessage(
                "NOT-X", NotificationType.ORDER_CONFIRMATION, NotificationChannel.EMAIL,
                "customer015@fail.invalid", "s", "b"));
        org.junit.jupiter.api.Assertions.assertFalse(failed.delivered());
        org.junit.jupiter.api.Assertions.assertEquals("mailbox_unavailable", failed.reason());
        var sent = sender.send(new NotificationSender.NotificationMessage(
                "NOT-Y", NotificationType.ORDER_CONFIRMATION, NotificationChannel.EMAIL,
                "customer006@example.com", "s", "b"));
        org.junit.jupiter.api.Assertions.assertTrue(sent.delivered());
        org.junit.jupiter.api.Assertions.assertNull(sent.reason());
    }

    static SendStockUnavailableNotificationInput stockInput(
            String orderId, String customerId, String email, String... skus) {
        var input = new SendStockUnavailableNotificationInput()
                .setOrderId(orderId)
                .setCustomerId(customerId)
                .setCustomerEmail(email);
        for (var sku : skus) {
            input.addUnavailableItems(
                    new StockUnavailableItemInput().setSku(sku).setRequestedQuantity(2).setAvailableQuantity(0));
        }
        return input;
    }

    @Test
    void sendStockUnavailableNotificationTest() {
        // ORD-006 (data.sql) has no STOCK_UNAVAILABLE notification yet: first delivery -> sent
        var notification = notificationsConsumerService.sendStockUnavailableNotification(
                stockInput("ORD-006", "CUST-006", "customer006@example.com", "SKU-004", "SKU-003"));

        var saved = notificationRepository.findAll().stream()
                .filter(n -> "ORD-006".equals(n.getOrderId()) && n.getType() == NotificationType.STOCK_UNAVAILABLE)
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), notification);
        org.junit.jupiter.api.Assertions.assertNotNull(notification.getId());
        org.junit.jupiter.api.Assertions.assertTrue(notification.getNotificationId().startsWith("NOT-"));
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationType.STOCK_UNAVAILABLE, notification.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, notification.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-006", notification.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("customer006@example.com", notification.getRecipient());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("SKU-004", "SKU-003"), notification.getSkus());
        org.junit.jupiter.api.Assertions.assertNotNull(notification.getSubject());
        org.junit.jupiter.api.Assertions.assertTrue(notification.getBody().contains("SKU-004"));
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), notification.getCreatedAt());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), notification.getSentAt());
        org.junit.jupiter.api.Assertions.assertNull(notification.getFailedAt());
        org.junit.jupiter.api.Assertions.assertNull(notification.getFailureReason());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.notifications.consumer.domain.events.StockUnavailableNotificationSent)
                events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(notification.getNotificationId(), event.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-006", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-006", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("SKU-004", "SKU-003"), event.getSkus());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, event.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("customer006@example.com", event.getRecipient());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getSentAt());
    }

    @Test
    void sendStockUnavailableNotificationRedeliveryIsNoOpTest() {
        // ORD-020 (data/jpa/Notification/6.json): STOCK_UNAVAILABLE NOT-006 already SENT; StockUnavailable redelivered
        var before = notificationRepository.findAll().size();

        var notification = notificationsConsumerService.sendStockUnavailableNotification(
                stockInput("ORD-020", "CUST-020", "customer020@example.com", "SKU-004"));

        org.junit.jupiter.api.Assertions.assertEquals(before, notificationRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertEquals("NOT-006", notification.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T09:55:10Z"), notification.getSentAt());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void sendStockUnavailableIdempotencyIsPerTypeTest() {
        // ORD-001 has an ORDER_CONFIRMATION (NOT-001), not a STOCK_UNAVAILABLE: the key is orderId AND type
        var notification = notificationsConsumerService.sendStockUnavailableNotification(
                stockInput("ORD-001", "CUST-001", "customer@example.com", "SKU-004"));

        org.junit.jupiter.api.Assertions.assertNotEquals("NOT-001", notification.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationType.STOCK_UNAVAILABLE, notification.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, context.eventPublisher().getEvents().size());
    }

    static SendOrderCancelledNotificationInput cancelledInput(
            String orderId, String customerId, String email, String reason) {
        return new SendOrderCancelledNotificationInput()
                .setOrderId(orderId)
                .setCustomerId(customerId)
                .setCustomerEmail(email)
                .setReason(reason);
    }

    @Test
    void sendOrderCancelledNotificationTest() {
        // ORD-018 (data.sql): no ORDER_CANCELLED notification yet: first delivery -> sent
        var notification = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("ORD-018", "CUST-018", "customer018@example.com", "PAYMENT_DECLINED"));

        var saved = notificationRepository.findAll().stream()
                .filter(n -> "ORD-018".equals(n.getOrderId()) && n.getType() == NotificationType.ORDER_CANCELLED)
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), notification);
        org.junit.jupiter.api.Assertions.assertNotNull(notification.getId());
        org.junit.jupiter.api.Assertions.assertTrue(notification.getNotificationId().startsWith("NOT-"));
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, notification.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-018", notification.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("customer018@example.com", notification.getRecipient());
        org.junit.jupiter.api.Assertions.assertTrue(notification.getBody().contains("ORD-018"));
        org.junit.jupiter.api.Assertions.assertTrue(notification.getBody().contains("PAYMENT_DECLINED"));
        org.junit.jupiter.api.Assertions.assertFalse(notification.getBody().contains("hold"));
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), notification.getCreatedAt());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), notification.getSentAt());
        org.junit.jupiter.api.Assertions.assertNull(notification.getFailedAt());

        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.notifications.consumer.domain.events.OrderCancelledNotificationSent)
                events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(notification.getNotificationId(), event.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals("ORD-018", event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals("CUST-018", event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_DECLINED", event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, event.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals("customer018@example.com", event.getRecipient());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getSentAt());
    }

    @Test
    void sendOrderCancelledNotificationVoidFailedSaysHoldMayShowTest() {
        var notification = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("ORD-018", "CUST-018", "customer018@example.com", "PAYMENT_VOID_FAILED"));

        org.junit.jupiter.api.Assertions.assertTrue(notification.getBody().contains("PAYMENT_VOID_FAILED"));
        org.junit.jupiter.api.Assertions.assertTrue(notification.getBody().contains("hold may still show"));
        var event = (com.arcadiaeditions.notifications.consumer.domain.events.OrderCancelledNotificationSent)
                context.eventPublisher().getEvents().get(0);
        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_VOID_FAILED", event.getReason());
    }

    @Test
    void sendOrderCancelledNotificationRedeliveryIsNoOpTest() {
        // ORD-014 (data/jpa/Notification/3.json): ORDER_CANCELLED already SENT; OrderCancelled redelivered
        var before = notificationRepository.findAll().size();

        var notification = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("ORD-014", "CUST-014", "customer014@example.com", "PAYMENT_DECLINED"));

        org.junit.jupiter.api.Assertions.assertEquals(before, notificationRepository.findAll().size());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationType.ORDER_CANCELLED, notification.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.SENT, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    private com.arcadiaeditions.notifications.consumer.domain.events.NotificationDeliveryFailed assertFailed(
            Notification notification, NotificationType type, String orderId, String customerId, String recipient) {
        org.junit.jupiter.api.Assertions.assertNotNull(notification.getId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.FAILED, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(type, notification.getType());
        org.junit.jupiter.api.Assertions.assertEquals("mailbox_unavailable", notification.getFailureReason());
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-10-14T10:00:00Z"), notification.getFailedAt());
        org.junit.jupiter.api.Assertions.assertNull(notification.getSentAt());
        var events = context.eventPublisher().getEvents();
        org.junit.jupiter.api.Assertions.assertEquals(1, events.size());
        var event = (com.arcadiaeditions.notifications.consumer.domain.events.NotificationDeliveryFailed) events.get(0);
        org.junit.jupiter.api.Assertions.assertEquals(notification.getNotificationId(), event.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals(orderId, event.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(customerId, event.getCustomerId());
        org.junit.jupiter.api.Assertions.assertEquals(type, event.getType());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationChannel.EMAIL, event.getChannel());
        org.junit.jupiter.api.Assertions.assertEquals(recipient, event.getRecipient());
        org.junit.jupiter.api.Assertions.assertEquals("mailbox_unavailable", event.getReason());
        org.junit.jupiter.api.Assertions.assertEquals(Instant.parse("2026-10-14T10:00:00Z"), event.getFailedAt());
        return event;
    }

    @Test
    void sendOrderConfirmationDeliveryFailedTest() {
        var notification = notificationsConsumerService.sendOrderConfirmation(
                confirmationInput("ORD-006", "CUST-006", "customer006@fail.invalid"));

        assertFailed(
                notification, NotificationType.ORDER_CONFIRMATION, "ORD-006", "CUST-006", "customer006@fail.invalid");
        var saved = notificationRepository.findAll().stream()
                .filter(n -> "ORD-006".equals(n.getOrderId()))
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.size());
        org.junit.jupiter.api.Assertions.assertSame(saved.get(0), notification);
    }

    @Test
    void sendStockUnavailableNotificationDeliveryFailedTest() {
        var notification = notificationsConsumerService.sendStockUnavailableNotification(
                stockInput("ORD-006", "CUST-006", "customer006@fail.invalid", "SKU-004", "SKU-003"));

        var event = assertFailed(
                notification, NotificationType.STOCK_UNAVAILABLE, "ORD-006", "CUST-006", "customer006@fail.invalid");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("SKU-004", "SKU-003"), event.getSkus());
    }

    @Test
    void sendOrderCancelledNotificationDeliveryFailedTest() {
        var notification = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("ORD-018", "CUST-018", "customer018@fail.invalid", "PAYMENT_DECLINED"));

        assertFailed(
                notification, NotificationType.ORDER_CANCELLED, "ORD-018", "CUST-018", "customer018@fail.invalid");
    }

    @Test
    void sendOrderCancelledNotificationFailedRedeliveryIsNoOpTest() {
        // ORD-015 (data/jpa/Notification/4.json): ORDER_CANCELLED NOT-004 already FAILED; redelivered -> unchanged, no event
        var notification = notificationsConsumerService.sendOrderCancelledNotification(
                cancelledInput("ORD-015", "CUST-015", "customer015@fail.invalid", "PAYMENT_RETRY_EXHAUSTED"));

        org.junit.jupiter.api.Assertions.assertEquals("NOT-004", notification.getNotificationId());
        org.junit.jupiter.api.Assertions.assertEquals(NotificationStatus.FAILED, notification.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }
}
