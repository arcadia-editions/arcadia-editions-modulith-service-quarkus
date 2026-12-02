package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.fulfillment.shipping.domain.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * EntityManager implementation of the Fulfillment repository port.
 */
@ApplicationScoped
public class FulfillmentRepositoryImpl implements FulfillmentRepository {

    private final EntityManager entityManager;

    @Inject
    public FulfillmentRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Fulfillment save(Fulfillment entity) {
        if (entity.getId() == null) {
            entityManager.persist(entity);
            return entity;
        }
        return entityManager.merge(entity);
    }

    @Override
    public List<Fulfillment> saveAll(List<Fulfillment> entities) {
        var saved = new ArrayList<Fulfillment>();
        for (var entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public Fulfillment findById(Long id) {
        return entityManager.find(Fulfillment.class, id);
    }

    @Override
    public void deleteById(Long id) {
        var found = findById(id);
        if (found != null) {
            delete(found);
        }
    }

    @Override
    public void delete(Fulfillment entity) {
        var managed = entityManager.contains(entity) ? entity : entityManager.merge(entity);
        entityManager.remove(managed);
    }

    @Override
    public List<Fulfillment> findAll() {
        return entityManager.createQuery("from Fulfillment", Fulfillment.class).getResultList();
    }

    @Override
    public List<Fulfillment> findAll(int page, int size) {
        return entityManager
                .createQuery("from Fulfillment", Fulfillment.class)
                .setFirstResult(page * size)
                .setMaxResults(size)
                .getResultList();
    }

    @Override
    public Optional<Fulfillment> findByOrderId(String orderId) {
        return entityManager
                .createQuery("from Fulfillment where orderId = :orderId", Fulfillment.class)
                .setParameter("orderId", orderId)
                .getResultStream()
                .findFirst();
    }
}
