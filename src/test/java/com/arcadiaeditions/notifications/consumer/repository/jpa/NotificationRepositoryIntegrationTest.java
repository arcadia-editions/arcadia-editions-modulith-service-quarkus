package com.arcadiaeditions.notifications.consumer.repository.jpa;

import com.arcadiaeditions.common.BaseRepositoryIntegrationTest;
import com.arcadiaeditions.notifications.consumer.domain.*;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestTransaction
public class NotificationRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    NotificationRepository notificationRepository;

    @Test
    void findAllTest() {
        var results = notificationRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var notification = notificationRepository.findById(id);
        if (notification == null) {
            throw new java.util.NoSuchElementException("Notification not found with id: " + id);
        }
        Assertions.assertNotNull(notification.getId());
        Assertions.assertNotNull(notification.getVersion());
    }

    @Test
    void findByOrderIdAndTypeTest() {
        // NOT-001: ORD-001 ORDER_CONFIRMATION; NOT-002: ORD-013 ORDER_CANCELLED (data.sql)
        var found = notificationRepository.findByOrderIdAndType("ORD-001", NotificationType.ORDER_CONFIRMATION);
        Assertions.assertTrue(found.isPresent());
        Assertions.assertEquals("NOT-001", found.get().getNotificationId());
        Assertions.assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-013", NotificationType.ORDER_CONFIRMATION)
                .isEmpty());
        Assertions.assertTrue(notificationRepository
                .findByOrderIdAndType("ORD-999", NotificationType.ORDER_CONFIRMATION)
                .isEmpty());
    }

    @Test
    void saveTest() {
        var notification = new Notification();
        notification.setNotificationId("");
        notification.setCustomerId("");
        notification.setOrderId("");
        notification.setSkus(List.of(""));
        notification.setType(NotificationType.values()[0]);
        notification.setChannel(NotificationChannel.values()[0]);
        notification.setStatus(NotificationStatus.values()[0]);
        notification.setSubject("");
        notification.setBody("");
        notification.setRecipient("");
        notification.setCreatedAt(Instant.now());
        notification.setSentAt(Instant.now());
        notification.setFailedAt(Instant.now());
        notification.setFailureReason("");

        var created = notificationRepository.save(notification);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var now = Instant.parse("2026-10-14T10:00:00Z");
        var notification = notificationRepository.findById(id);
        if (notification == null) {
            throw new java.util.NoSuchElementException("Notification not found with id: " + id);
        }
        notification.setNotificationId("");
        notification.setCustomerId("");
        notification.setOrderId("");
        notification.setSkus(List.of(""));
        notification.setType(NotificationType.values()[0]);
        notification.setChannel(NotificationChannel.values()[0]);
        notification.setStatus(NotificationStatus.values()[0]);
        notification.setSubject("");
        notification.setBody("");
        notification.setRecipient("");
        notification.setCreatedAt(now);
        notification.setSentAt(now);
        notification.setFailedAt(now);
        notification.setFailureReason("");

        notificationRepository.save(notification);
        entityManager.flush();
        entityManager.clear();
        var updated = notificationRepository.findById(id);
        if (updated == null) {
            throw new java.util.NoSuchElementException("Notification not found with id: " + id);
        }
        Assertions.assertEquals("", updated.getNotificationId());
        Assertions.assertEquals("", updated.getCustomerId());
        Assertions.assertEquals("", updated.getOrderId());
        Assertions.assertEquals(List.of(""), updated.getSkus());
        Assertions.assertEquals(NotificationType.values()[0], updated.getType());
        Assertions.assertEquals(NotificationChannel.values()[0], updated.getChannel());
        Assertions.assertEquals(NotificationStatus.values()[0], updated.getStatus());
        Assertions.assertEquals("", updated.getSubject());
        Assertions.assertEquals("", updated.getBody());
        Assertions.assertEquals("", updated.getRecipient());
        Assertions.assertEquals(now, updated.getCreatedAt());
        Assertions.assertEquals(now, updated.getSentAt());
        Assertions.assertEquals(now, updated.getFailedAt());
        Assertions.assertEquals("", updated.getFailureReason());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        notificationRepository.deleteById(id);
        var notFound = notificationRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
