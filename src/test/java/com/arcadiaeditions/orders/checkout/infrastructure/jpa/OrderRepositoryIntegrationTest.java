package com.arcadiaeditions.orders.checkout.infrastructure.jpa;

import com.arcadiaeditions.common.BaseRepositoryIntegrationTest;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.OrderRepository;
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
public class OrderRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    OrderRepository orderRepository;

    @Test
    void findAllTest() {
        var results = orderRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var order = orderRepository.findById(id);
        if (order == null) {
            throw new java.util.NoSuchElementException("Order not found with id: " + id);
        }
        Assertions.assertNotNull(order.getId());
        Assertions.assertNotNull(order.getVersion());
    }

    @Test
    void findByOrderIdTest() {
        var order = orderRepository.findByOrderId("ORD-003");
        Assertions.assertTrue(order.isPresent());
        Assertions.assertEquals("CUST-003", order.get().getCustomerId());
        Assertions.assertTrue(orderRepository.findByOrderId("ORD-NOPE").isEmpty());
    }

    @Test
    void saveTest() {
        var order = new Order();
        order.setOrderId("");
        order.setStatus(OrderStatus.values()[0]);
        order.setCustomerId("");
        order.setCustomerEmail("");
        order.setPaymentMethodId("");
        order.setItems(List.of(new OrderItem()));
        order.setShippingAddress(new ShippingAddress());
        order.setTotalAmount(BigDecimal.valueOf(0));
        order.setCurrency("");
        order.setCreatedAt(Instant.now());
        order.setConfirmedAt(Instant.now());
        order.setCancelledAt(Instant.now());
        order.setCancellationReason("");

        var created = orderRepository.save(order);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var now = Instant.parse("2026-10-14T10:00:00Z");
        var order = orderRepository.findById(id);
        if (order == null) {
            throw new java.util.NoSuchElementException("Order not found with id: " + id);
        }
        order.setOrderId("");
        order.setStatus(OrderStatus.values()[0]);
        order.setCustomerId("");
        order.setCustomerEmail("");
        order.setPaymentMethodId("");
        order.setItems(List.of(new OrderItem()));
        order.setShippingAddress(new ShippingAddress());
        order.setTotalAmount(BigDecimal.valueOf(0));
        order.setCurrency("");
        order.setCreatedAt(now);
        order.setConfirmedAt(now);
        order.setCancelledAt(now);
        order.setCancellationReason("");

        orderRepository.save(order);
        entityManager.flush();
        entityManager.clear();
        var updated = orderRepository.findById(id);
        if (updated == null) {
            throw new java.util.NoSuchElementException("Order not found with id: " + id);
        }
        Assertions.assertEquals("", updated.getOrderId());
        Assertions.assertEquals(OrderStatus.values()[0], updated.getStatus());
        Assertions.assertEquals("", updated.getCustomerId());
        Assertions.assertEquals("", updated.getCustomerEmail());
        Assertions.assertEquals("", updated.getPaymentMethodId());
        Assertions.assertEquals(List.of(new OrderItem()), updated.getItems());
        Assertions.assertEquals(new ShippingAddress(), updated.getShippingAddress());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(updated.getTotalAmount()));
        Assertions.assertEquals("", updated.getCurrency());
        Assertions.assertEquals(now, updated.getCreatedAt());
        Assertions.assertEquals(now, updated.getConfirmedAt());
        Assertions.assertEquals(now, updated.getCancelledAt());
        Assertions.assertEquals("", updated.getCancellationReason());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        orderRepository.deleteById(id);
        var notFound = orderRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
