package com.arcadiaeditions.catalog.products;

import com.arcadiaeditions.catalog.products.domain.*;
import com.arcadiaeditions.common.BaseRepositoryIntegrationTest;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestTransaction
public class ProductRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    ProductRepository productRepository;

    @Test
    void findAllTest() {
        var results = productRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var product = productRepository.findById(id);
        if (product == null) {
            throw new java.util.NoSuchElementException("Product not found with id: " + id);
        }
        Assertions.assertNotNull(product.getId());
        Assertions.assertNotNull(product.getVersion());
    }

    @Test
    void saveTest() {
        var product = new Product();
        product.setSku("");
        product.setName("");
        product.setDescription("");
        product.setPrice(BigDecimal.valueOf(0));
        product.setCurrency("");
        product.setEditionSize(0);
        product.setTrackingMode(InventoryTrackingMode.values()[0]);
        product.setLaunchAt(Instant.now());
        product.setStatus(ProductStatus.values()[0]);

        var created = productRepository.save(product);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var product = productRepository.findById(id);
        if (product == null) {
            throw new java.util.NoSuchElementException("Product not found with id: " + id);
        }
        product.setSku("");
        product.setName("");
        product.setDescription("");
        product.setPrice(BigDecimal.valueOf(0));
        product.setCurrency("");
        product.setEditionSize(0);
        product.setTrackingMode(InventoryTrackingMode.values()[0]);
        product.setLaunchAt(Instant.now());
        product.setStatus(ProductStatus.values()[0]);

        var updated = productRepository.save(product);
        Assertions.assertEquals("", updated.getSku());
        Assertions.assertEquals("", updated.getName());
        Assertions.assertEquals("", updated.getDescription());
        Assertions.assertEquals(BigDecimal.valueOf(0), updated.getPrice());
        Assertions.assertEquals("", updated.getCurrency());
        Assertions.assertEquals(0, updated.getEditionSize());
        Assertions.assertEquals(InventoryTrackingMode.values()[0], updated.getTrackingMode());
        Assertions.assertEquals(Instant.now(), updated.getLaunchAt());
        Assertions.assertEquals(ProductStatus.values()[0], updated.getStatus());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        productRepository.deleteById(id);
        var notFound = productRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
