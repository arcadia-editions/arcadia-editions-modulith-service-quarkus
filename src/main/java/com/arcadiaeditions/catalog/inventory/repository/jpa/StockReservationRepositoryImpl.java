package com.arcadiaeditions.catalog.inventory.repository.jpa;

import com.arcadiaeditions.catalog.inventory.domain.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;

/**
 * EntityManager implementation of the StockReservation repository port.
 */
@ApplicationScoped
public class StockReservationRepositoryImpl implements StockReservationRepository {

    private final EntityManager entityManager;

    @Inject
    public StockReservationRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public StockReservation save(StockReservation entity) {
        if (entity.getId() == null) {
            entityManager.persist(entity);
            return entity;
        }
        return entityManager.merge(entity);
    }

    @Override
    public List<StockReservation> saveAll(List<StockReservation> entities) {
        var saved = new ArrayList<StockReservation>();
        for (var entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public StockReservation findById(Long id) {
        return entityManager.find(StockReservation.class, id);
    }

    @Override
    public void deleteById(Long id) {
        var found = findById(id);
        if (found != null) {
            delete(found);
        }
    }

    @Override
    public void delete(StockReservation entity) {
        var managed = entityManager.contains(entity) ? entity : entityManager.merge(entity);
        entityManager.remove(managed);
    }

    @Override
    public List<StockReservation> findAll() {
        return entityManager
                .createQuery("from StockReservation", StockReservation.class)
                .getResultList();
    }

    @Override
    public List<StockReservation> findAll(int page, int size) {
        return entityManager
                .createQuery("from StockReservation", StockReservation.class)
                .setFirstResult(page * size)
                .setMaxResults(size)
                .getResultList();
    }

    @Override
    public List<StockReservation> findByOrderId(String orderId) {
        return entityManager
                .createQuery("from StockReservation where orderId = :orderId order by id", StockReservation.class)
                .setParameter("orderId", orderId)
                .getResultList();
    }

    @Override
    public List<StockReservation> findByOrderIdForUpdate(String orderId) {
        return entityManager
                .createQuery("from StockReservation where orderId = :orderId order by id", StockReservation.class)
                .setParameter("orderId", orderId)
                .setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    @Override
    public List<StockReservation> findByStatusAndExpiresAtLessThanEqual(
            ReservationStatus status, java.time.Instant expiresAt) {
        return entityManager
                .createQuery(
                        "from StockReservation where status = :status and expiresAt <= :expiresAt order by orderId, id",
                        StockReservation.class)
                .setParameter("status", status)
                .setParameter("expiresAt", expiresAt)
                .getResultList();
    }
}
