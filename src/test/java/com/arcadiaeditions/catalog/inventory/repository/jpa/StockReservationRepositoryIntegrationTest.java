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
    void findByOrderIdForUpdateTest() {
        var found = stockReservationRepository.findByOrderIdForUpdate("ORD-002");
        Assertions.assertEquals(2, found.size());
        Assertions.assertTrue(found.stream().allMatch(r -> "ORD-002".equals(r.getOrderId())));
        Assertions.assertTrue(found.get(0).getId() < found.get(1).getId(), "ordered by id");
        found.forEach(r -> Assertions.assertEquals(
                jakarta.persistence.LockModeType.PESSIMISTIC_WRITE, entityManager.getLockMode(r)));
        Assertions.assertTrue(stockReservationRepository.findByOrderIdForUpdate("ORD-UNKNOWN").isEmpty());
    }

    @Test
    void findByStatusAndExpiresAtLessThanEqualTest() {
        // fixtures: only ORD-027 (09:55:27) and ORD-028 (09:55:28) are RESERVED past the test now 10:00:00
        var now = Instant.parse("2026-10-14T10:00:00Z");
        var found = stockReservationRepository.findByStatusAndExpiresAtLessThanEqual(ReservationStatus.RESERVED, now);
        Assertions.assertEquals(List.of("ORD-027", "ORD-028"), found.stream().map(StockReservation::getOrderId).toList());
        Assertions.assertTrue(found.stream().allMatch(r -> r.getStatus() == ReservationStatus.RESERVED));
        // the bound is inclusive: a deadline equal to now is due
        var atDeadline = stockReservationRepository.findByStatusAndExpiresAtLessThanEqual(
                ReservationStatus.RESERVED, Instant.parse("2026-10-14T09:55:27Z"));
        Assertions.assertEquals(List.of("ORD-027"), atDeadline.stream().map(StockReservation::getOrderId).toList());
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
        var now = Instant.parse("2026-10-14T10:00:00Z");
        var stockReservation = stockReservationRepository.findById(id);
        if (stockReservation == null) {
            throw new java.util.NoSuchElementException("StockReservation not found with id: " + id);
        }
        stockReservation.setReservationId("");
        stockReservation.setOrderId("");
        stockReservation.setSku("");
        stockReservation.setQuantity(0);
        stockReservation.setStatus(ReservationStatus.values()[0]);
        stockReservation.setReservedAt(now);
        stockReservation.setExpiresAt(now);
        stockReservation.setConfirmedAt(now);
        stockReservation.setReleasedAt(now);
        stockReservation.setReleaseReason(StockReleaseReason.values()[0]);

        stockReservationRepository.save(stockReservation);
        entityManager.flush();
        entityManager.clear();
        var updated = stockReservationRepository.findById(id);
        if (updated == null) {
            throw new java.util.NoSuchElementException("StockReservation not found with id: " + id);
        }
        Assertions.assertEquals("", updated.getReservationId());
        Assertions.assertEquals("", updated.getOrderId());
        Assertions.assertEquals("", updated.getSku());
        Assertions.assertEquals(0, updated.getQuantity());
        Assertions.assertEquals(ReservationStatus.values()[0], updated.getStatus());
        Assertions.assertEquals(now, updated.getReservedAt());
        Assertions.assertEquals(now, updated.getExpiresAt());
        Assertions.assertEquals(now, updated.getConfirmedAt());
        Assertions.assertEquals(now, updated.getReleasedAt());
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
