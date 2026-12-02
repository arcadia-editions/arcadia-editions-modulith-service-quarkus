package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.common.BaseRepositoryIntegrationTest;
import com.arcadiaeditions.fulfillment.shipping.domain.*;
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
public class FulfillmentRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    FulfillmentRepository fulfillmentRepository;

    @Test
    void findAllTest() {
        var results = fulfillmentRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var fulfillment = fulfillmentRepository.findById(id);
        if (fulfillment == null) {
            throw new java.util.NoSuchElementException("Fulfillment not found with id: " + id);
        }
        Assertions.assertNotNull(fulfillment.getId());
        Assertions.assertNotNull(fulfillment.getVersion());
    }

    @Test
    void findByOrderIdTest() {
        // data.sql: FUL-001 for ORD-001; ORD-004 has no Fulfillment yet
        var found = fulfillmentRepository.findByOrderId("ORD-001");
        Assertions.assertTrue(found.isPresent());
        Assertions.assertEquals("FUL-001", found.get().getFulfillmentId());
        Assertions.assertTrue(fulfillmentRepository.findByOrderId("ORD-004").isEmpty());
    }

    @Test
    void saveTest() {
        var fulfillment = new Fulfillment();
        fulfillment.setFulfillmentId("");
        fulfillment.setOrderId("");
        fulfillment.setCustomerId("");
        fulfillment.setStatus(FulfillmentStatus.values()[0]);
        fulfillment.setShippingAddress(new ShippingAddress());
        fulfillment.setItems(List.of(new FulfillmentItem()));
        fulfillment.setCarrierCode("");
        fulfillment.setTrackingNumber("");
        fulfillment.setScheduledAt(Instant.now());
        fulfillment.setReadyAt(Instant.now());
        fulfillment.setFailedAt(Instant.now());
        fulfillment.setFailureReason("");
        fulfillment.setPaymentCapturedAt(Instant.now());
        fulfillment.setCancelledAt(Instant.now());
        fulfillment.setCancellationReason("");

        var created = fulfillmentRepository.save(fulfillment);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var now = Instant.parse("2026-10-14T10:00:00Z");
        var fulfillment = fulfillmentRepository.findById(id);
        if (fulfillment == null) {
            throw new java.util.NoSuchElementException("Fulfillment not found with id: " + id);
        }
        fulfillment.setFulfillmentId("");
        fulfillment.setOrderId("");
        fulfillment.setCustomerId("");
        fulfillment.setStatus(FulfillmentStatus.values()[0]);
        fulfillment.setShippingAddress(new ShippingAddress());
        fulfillment.setItems(List.of(new FulfillmentItem()));
        fulfillment.setCarrierCode("");
        fulfillment.setTrackingNumber("");
        fulfillment.setScheduledAt(now);
        fulfillment.setReadyAt(now);
        fulfillment.setFailedAt(now);
        fulfillment.setFailureReason("");
        fulfillment.setPaymentCapturedAt(now);
        fulfillment.setCancelledAt(now);
        fulfillment.setCancellationReason("");

        fulfillmentRepository.save(fulfillment);
        entityManager.flush();
        entityManager.clear();
        var updated = fulfillmentRepository.findById(id);
        if (updated == null) {
            throw new java.util.NoSuchElementException("Fulfillment not found with id: " + id);
        }
        Assertions.assertEquals("", updated.getFulfillmentId());
        Assertions.assertEquals("", updated.getOrderId());
        Assertions.assertEquals("", updated.getCustomerId());
        Assertions.assertEquals(FulfillmentStatus.values()[0], updated.getStatus());
        Assertions.assertEquals(new ShippingAddress(), updated.getShippingAddress());
        Assertions.assertEquals(List.of(new FulfillmentItem()), updated.getItems());
        Assertions.assertEquals("", updated.getCarrierCode());
        Assertions.assertEquals("", updated.getTrackingNumber());
        Assertions.assertEquals(now, updated.getScheduledAt());
        Assertions.assertEquals(now, updated.getReadyAt());
        Assertions.assertEquals(now, updated.getFailedAt());
        Assertions.assertEquals("", updated.getFailureReason());
        Assertions.assertEquals(now, updated.getPaymentCapturedAt());
        Assertions.assertEquals(now, updated.getCancelledAt());
        Assertions.assertEquals("", updated.getCancellationReason());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        fulfillmentRepository.deleteById(id);
        var notFound = fulfillmentRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
