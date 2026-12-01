package com.arcadiaeditions.catalog.inventory.repository.jpa;

import com.arcadiaeditions.catalog.inventory.domain.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * EntityManager implementation of the InventoryPosition repository port.
 */
@ApplicationScoped
public class InventoryPositionRepositoryImpl implements InventoryPositionRepository {

    private final EntityManager entityManager;

    @Inject
    public InventoryPositionRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public InventoryPosition save(InventoryPosition entity) {
        if (entity.getId() == null) {
            entityManager.persist(entity);
            return entity;
        }
        return entityManager.merge(entity);
    }

    @Override
    public List<InventoryPosition> saveAll(List<InventoryPosition> entities) {
        var saved = new ArrayList<InventoryPosition>();
        for (var entity : entities) {
            saved.add(save(entity));
        }
        return saved;
    }

    @Override
    public InventoryPosition findById(Long id) {
        return entityManager.find(InventoryPosition.class, id);
    }

    @Override
    public void deleteById(Long id) {
        var found = findById(id);
        if (found != null) {
            delete(found);
        }
    }

    @Override
    public void delete(InventoryPosition entity) {
        var managed = entityManager.contains(entity) ? entity : entityManager.merge(entity);
        entityManager.remove(managed);
    }

    @Override
    public List<InventoryPosition> findAll() {
        return entityManager
                .createQuery("from InventoryPosition", InventoryPosition.class)
                .getResultList();
    }

    @Override
    public List<InventoryPosition> findAll(int page, int size) {
        return entityManager
                .createQuery("from InventoryPosition", InventoryPosition.class)
                .setFirstResult(page * size)
                .setMaxResults(size)
                .getResultList();
    }

    @Override
    public Optional<InventoryPosition> findBySku(String sku) {
        return entityManager
                .createQuery("from InventoryPosition where sku = :sku", InventoryPosition.class)
                .setParameter("sku", sku)
                .setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
                .getResultStream()
                .findFirst();
    }
}
