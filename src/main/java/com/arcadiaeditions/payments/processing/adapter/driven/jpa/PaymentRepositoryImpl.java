package com.arcadiaeditions.payments.processing.adapter.driven.jpa;

import com.arcadiaeditions.payments.processing.application.port.driven.jpa.PaymentRepository;
import com.arcadiaeditions.payments.processing.domain.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * EntityManager implementation of the Payment repository port.
 */
@ApplicationScoped
public class PaymentRepositoryImpl implements PaymentRepository {

    private final EntityManager entityManager;

    @Inject
    public PaymentRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Payment save(Payment entity) {
        if (entity.getId() == null) {
            entityManager.persist(entity);
            return entity;
        }
        return entityManager.merge(entity);
    }

    @Override
    public List<Payment> saveAll(List<Payment> entities) {
        var saved = new ArrayList<Payment>();
        for (var entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public Payment findById(Long id) {
        return entityManager.find(Payment.class, id);
    }

    @Override
    public void deleteById(Long id) {
        var found = findById(id);
        if (found != null) {
            delete(found);
        }
    }

    @Override
    public void delete(Payment entity) {
        var managed = entityManager.contains(entity) ? entity : entityManager.merge(entity);
        entityManager.remove(managed);
    }

    @Override
    public List<Payment> findAll() {
        return entityManager.createQuery("from Payment", Payment.class).getResultList();
    }

    @Override
    public List<Payment> findAll(int page, int size) {
        return entityManager
                .createQuery("from Payment", Payment.class)
                .setFirstResult(page * size)
                .setMaxResults(size)
                .getResultList();
    }

    @Override
    public Optional<Payment> findByOrderId(String orderId) {
        return entityManager
                .createQuery("from Payment where orderId = :orderId", Payment.class)
                .setParameter("orderId", orderId)
                .getResultStream()
                .findFirst();
    }
}
