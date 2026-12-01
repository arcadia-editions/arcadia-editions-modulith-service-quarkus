package com.arcadiaeditions.catalog.inventory.service.impl;

import com.arcadiaeditions.catalog.inventory.config.*;
import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.inmemory.*;
import com.arcadiaeditions.catalog.inventory.service.*;
import com.arcadiaeditions.catalog.inventory.service.dtos.*;
import com.arcadiaeditions.catalog.inventory.service.impl.mappers.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for InventoryService.
 */
public class InventoryServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final InventoryService inventoryService = context.inventoryService();

    final StockReservationRepositoryInMemory stockReservationRepository = context.stockReservationRepository();
    final InventoryPositionRepositoryInMemory inventoryPositionRepository = context.inventoryPositionRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    private InventoryPosition position(String sku) {
        return inventoryPositionRepository.findAll().stream()
                .filter(p -> p.getSku().equals(sku))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void reserveStockTest() {
        // fixtures: SKU-001 available 9, reserved 0; SKU-002 available 20, reserved 7
        var input = new ReserveStockInput()
                .setOrderId("ORD-NEW")
                .addItems(new ReserveStockItemInput().setSku("SKU-001").setQuantity(2))
                .addItems(new ReserveStockItemInput().setSku("SKU-002").setQuantity(3));

        var result = inventoryService.reserveStock(input);

        var now = context.clock().instant();
        var expiresAt = now.plus(Duration.ofMinutes(10));
        org.junit.jupiter.api.Assertions.assertEquals(ReserveStockOutcome.RESERVED, result.getOutcome());
        org.junit.jupiter.api.Assertions.assertNull(result.getUnavailable());
        var reserved = result.getReserved();
        org.junit.jupiter.api.Assertions.assertEquals("ORD-NEW", reserved.getOrderId());
        org.junit.jupiter.api.Assertions.assertEquals(expiresAt, reserved.getExpiresAt());
        org.junit.jupiter.api.Assertions.assertEquals(2, reserved.getReservations().size());
        for (var line : reserved.getReservations()) {
            org.junit.jupiter.api.Assertions.assertNotNull(line.getReservationId());
            org.junit.jupiter.api.Assertions.assertEquals(now, line.getReservedAt());
        }
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("SKU-001", "SKU-002"),
                reserved.getReservations().stream().map(StockReservedLine::getSku).toList());
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of(2, 3),
                reserved.getReservations().stream().map(StockReservedLine::getQuantity).toList());

        var saved = stockReservationRepository.findAll().stream()
                .filter(r -> "ORD-NEW".equals(r.getOrderId()))
                .toList();
        org.junit.jupiter.api.Assertions.assertEquals(2, saved.size());
        for (var r : saved) {
            org.junit.jupiter.api.Assertions.assertEquals(ReservationStatus.RESERVED, r.getStatus());
            org.junit.jupiter.api.Assertions.assertEquals(now, r.getReservedAt());
            org.junit.jupiter.api.Assertions.assertEquals(expiresAt, r.getExpiresAt());
        }

        org.junit.jupiter.api.Assertions.assertEquals(7, position("SKU-001").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(2, position("SKU-001").getReservedQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(17, position("SKU-002").getAvailableQuantity());
        org.junit.jupiter.api.Assertions.assertEquals(10, position("SKU-002").getReservedQuantity());
    }

    @Test
    void releaseStockTest() { // TODO: implement this test
    }

    @Test
    void expireReservationTest() { // TODO: implement this test
    }

    @Test
    void confirmStockReservationTest() { // TODO: implement this test
    }
}
