package com.arcadiaeditions.notifications.consumer.repository.jpa;

import com.arcadiaeditions.notifications.consumer.domain.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * EntityManager implementation of the Notification repository port.
 */
@ApplicationScoped
public class NotificationRepositoryImpl implements NotificationRepository {

    private final EntityManager entityManager;

    @Inject
    public NotificationRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Notification save(Notification entity) {
        if (entity.getId() == null) {
            entityManager.persist(entity);
            return entity;
        }
        return entityManager.merge(entity);
    }

    @Override
    public List<Notification> saveAll(List<Notification> entities) {
        var saved = new ArrayList<Notification>();
        for (var entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public Notification findById(Long id) {
        return entityManager.find(Notification.class, id);
    }

    @Override
    public void deleteById(Long id) {
        var found = findById(id);
        if (found != null) {
            delete(found);
        }
    }

    @Override
    public void delete(Notification entity) {
        var managed = entityManager.contains(entity) ? entity : entityManager.merge(entity);
        entityManager.remove(managed);
    }

    @Override
    public List<Notification> findAll() {
        return entityManager
                .createQuery("from Notification", Notification.class)
                .getResultList();
    }

    @Override
    public List<Notification> findAll(int page, int size) {
        return entityManager
                .createQuery("from Notification", Notification.class)
                .setFirstResult(page * size)
                .setMaxResults(size)
                .getResultList();
    }

    @Override
    public Optional<Notification> findByOrderIdAndType(String orderId, NotificationType type) {
        return entityManager
                .createQuery("from Notification where orderId = :orderId and type = :type", Notification.class)
                .setParameter("orderId", orderId)
                .setParameter("type", type)
                .getResultStream()
                .findFirst();
    }
}
