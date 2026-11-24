package com.arcadiaeditions.catalog.products;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadiaeditions.catalog.products.config.*;
import com.arcadiaeditions.catalog.products.domain.*;
import com.arcadiaeditions.catalog.products.dtos.*;
import com.arcadiaeditions.catalog.products.inmemory.*;
import com.arcadiaeditions.catalog.products.mappers.*;
import java.math.BigDecimal;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for ProductCatalogService.
 */
public class ProductCatalogServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final ProductCatalogService productCatalogService = context.productCatalogService();

    final ProductRepositoryInMemory productRepository = context.productRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void createProductTest() {
        var input = new CreateProductInput();
        input.setSku("");
        input.setName("");
        input.setDescription("");
        input.setPrice(BigDecimal.valueOf(0));
        input.setCurrency("");
        input.setEditionSize(0);
        input.setTrackingMode(InventoryTrackingMode.values()[0]);
        input.setLaunchAt(Instant.now());
        var product = productCatalogService.createProduct(input);
        assertNotNull(product.getId());
        assertTrue(productRepository.containsEntity(product));
    }

    @Test
    void updateProductTest() {
        Long id = 1L;
        var input = new UpdateProductInput();
        input.setName("");
        input.setDescription("");
        input.setPrice(BigDecimal.valueOf(0));
        input.setCurrency("");
        input.setLaunchAt(Instant.now());
        var product = productCatalogService.updateProduct(id, input);
        assertNotNull(product);
        assertTrue(productRepository.containsEntity(product));
    }

    @Test
    void publishProductTest() { // TODO: implement this test
    }

    @Test
    void retireProductTest() { // TODO: implement this test
    }
}
