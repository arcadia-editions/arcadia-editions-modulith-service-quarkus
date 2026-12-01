package com.arcadiaeditions.catalog.inventory.repository.jpa;

import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.common.BaseRepositoryIntegrationTest;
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
public class InventoryPositionRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    InventoryPositionRepository inventoryPositionRepository;

    @Test
    void findAllTest() {
        var results = inventoryPositionRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findBySkuTest() {
        var found = inventoryPositionRepository.findBySku("SKU-001");
        Assertions.assertTrue(found.isPresent());
        Assertions.assertEquals(9, found.get().getAvailableQuantity());
        Assertions.assertEquals(0, found.get().getReservedQuantity());
        Assertions.assertEquals(1, found.get().getSoldQuantity());
        Assertions.assertTrue(inventoryPositionRepository.findBySku("SKU-UNKNOWN").isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var inventoryPosition = inventoryPositionRepository.findById(id);
        if (inventoryPosition == null) {
            throw new java.util.NoSuchElementException("InventoryPosition not found with id: " + id);
        }
        Assertions.assertNotNull(inventoryPosition.getId());
        Assertions.assertNotNull(inventoryPosition.getVersion());
    }

    @Test
    void saveTest() {
        var inventoryPosition = new InventoryPosition();
        inventoryPosition.setSku("");
        inventoryPosition.setAvailableQuantity(0);
        inventoryPosition.setReservedQuantity(0);
        inventoryPosition.setSoldQuantity(0);

        var created = inventoryPositionRepository.save(inventoryPosition);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var inventoryPosition = inventoryPositionRepository.findById(id);
        if (inventoryPosition == null) {
            throw new java.util.NoSuchElementException("InventoryPosition not found with id: " + id);
        }
        inventoryPosition.setSku("");
        inventoryPosition.setAvailableQuantity(0);
        inventoryPosition.setReservedQuantity(0);
        inventoryPosition.setSoldQuantity(0);

        var updated = inventoryPositionRepository.save(inventoryPosition);
        Assertions.assertEquals("", updated.getSku());
        Assertions.assertEquals(0, updated.getAvailableQuantity());
        Assertions.assertEquals(0, updated.getReservedQuantity());
        Assertions.assertEquals(0, updated.getSoldQuantity());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        inventoryPositionRepository.deleteById(id);
        var notFound = inventoryPositionRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
