package com.arcadiaeditions.catalog.inventory.repository.jpa.inmemory;

import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.InventoryPositionRepository;

public class InventoryPositionRepositoryInMemory extends InMemoryJpaRepository<InventoryPosition, Long>
        implements InventoryPositionRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(InventoryPosition entity) {
        return entity.getId();
    }

    @Override
    protected void setId(InventoryPosition entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }

    @Override
    public java.util.Optional<InventoryPosition> findBySku(String sku) {
        return entities.values().stream().filter(p -> sku.equals(p.getSku())).findFirst();
    }
}
