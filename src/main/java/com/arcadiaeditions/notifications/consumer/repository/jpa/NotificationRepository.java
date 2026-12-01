package com.arcadiaeditions.notifications.consumer.repository.jpa;

import com.arcadiaeditions.notifications.consumer.domain.*;
import java.util.List;
import java.util.Optional;

/**
 * Outbound repository port for the Notification entity.
 */
public interface NotificationRepository {

    Notification save(Notification entity);

    List<Notification> saveAll(List<Notification> entities);

    Notification findById(Long id);

    void deleteById(Long id);

    void delete(Notification entity);

    List<Notification> findAll();

    List<Notification> findAll(int page, int size);

    /** One notification per order and type: the idempotency key of the send commands. */
    Optional<Notification> findByOrderIdAndType(String orderId, NotificationType type);
}
