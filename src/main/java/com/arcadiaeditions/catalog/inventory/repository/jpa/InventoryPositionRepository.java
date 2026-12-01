package com.arcadiaeditions.catalog.inventory.repository.jpa;

import com.arcadiaeditions.catalog.inventory.domain.*;
import java.util.List;
import java.util.Optional;

/**
 * Outbound repository port for the InventoryPosition entity.
 */
public interface InventoryPositionRepository {

    InventoryPosition save(InventoryPosition entity);

    List<InventoryPosition> saveAll(List<InventoryPosition> entities);

    InventoryPosition findById(Long id);

    void deleteById(Long id);

    void delete(InventoryPosition entity);

    List<InventoryPosition> findAll();

    List<InventoryPosition> findAll(int page, int size);

    /** Loads the position of the sku under a pessimistic write lock. */
    Optional<InventoryPosition> findBySku(String sku);
}
