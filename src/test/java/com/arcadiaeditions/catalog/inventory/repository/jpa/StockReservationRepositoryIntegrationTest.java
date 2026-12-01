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
public class StockReservationRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    StockReservationRepository stockReservationRepository;

    @Test
    void findAllTest() {
        var results = stockReservationRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByOrderIdTest() {
        var found = stockReservationRepository.findByOrderId("ORD-002");
        Assertions.assertEquals(2, found.size());
        Assertions.assertTrue(found.stream().allMatch(r -> "ORD-002".equals(r.getOrderId())));
        Assertions.assertTrue(stockReservationRepository.findByOrderId("ORD-UNKNOWN").isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var stockReservation = stockReservationRepository.findById(id);
        if (stockReservation == null) {
            throw new java.util.NoSuchElementException("StockReservation not found with id: " + id);
        }
        Assertions.assertNotNull(stockReservation.getId());
        Assertions.assertNotNull(stockReservation.getVersion());
    }

    @Test
    void saveTest() {
        var stockReservation = new StockReservation();
        stockReservation.setReservationId("");
        stockReservation.setOrderId("");
        stockReservation.setSku("");
        stockReservation.setQuantity(0);
        stockReservation.setStatus(ReservationStatus.values()[0]);
        stockReservation.setReservedAt(Instant.now());
        stockReservation.setExpiresAt(Instant.now());
        stockReservation.setConfirmedAt(Instant.now());
        stockReservation.setReleasedAt(Instant.now());
        stockReservation.setReleaseReason(StockReleaseReason.values()[0]);

        var created = stockReservationRepository.save(stockReservation);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var stockReservation = stockReservationRepository.findById(id);
        if (stockReservation == null) {
            throw new java.util.NoSuchElementException("StockReservation not found with id: " + id);
        }
        stockReservation.setReservationId("");
        stockReservation.setOrderId("");
        stockReservation.setSku("");
        stockReservation.setQuantity(0);
        stockReservation.setStatus(ReservationStatus.values()[0]);
        stockReservation.setReservedAt(Instant.now());
        stockReservation.setExpiresAt(Instant.now());
        stockReservation.setConfirmedAt(Instant.now());
        stockReservation.setReleasedAt(Instant.now());
        stockReservation.setReleaseReason(StockReleaseReason.values()[0]);

        var updated = stockReservationRepository.save(stockReservation);
        Assertions.assertEquals("", updated.getReservationId());
        Assertions.assertEquals("", updated.getOrderId());
        Assertions.assertEquals("", updated.getSku());
        Assertions.assertEquals(0, updated.getQuantity());
        Assertions.assertEquals(ReservationStatus.values()[0], updated.getStatus());
        Assertions.assertEquals(Instant.now(), updated.getReservedAt());
        Assertions.assertEquals(Instant.now(), updated.getExpiresAt());
        Assertions.assertEquals(Instant.now(), updated.getConfirmedAt());
        Assertions.assertEquals(Instant.now(), updated.getReleasedAt());
        Assertions.assertEquals(StockReleaseReason.values()[0], updated.getReleaseReason());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        stockReservationRepository.deleteById(id);
        var notFound = stockReservationRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
