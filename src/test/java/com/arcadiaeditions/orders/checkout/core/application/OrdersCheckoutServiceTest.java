package com.arcadiaeditions.orders.checkout.core.application;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.arcadiaeditions.orders.checkout.config.*;
import com.arcadiaeditions.orders.checkout.core.application.mappers.*;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.*;
import com.arcadiaeditions.orders.checkout.infrastructure.jpa.inmemory.*;
import java.time.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceptance Test for OrdersCheckoutService.
 */
public class OrdersCheckoutServiceTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();
    final OrdersCheckoutService ordersCheckoutService = context.ordersCheckoutService();

    final OrderRepositoryInMemory orderRepository = context.orderRepository();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void startOrderCheckoutTest() { // TODO: implement this test
    }

    @Test
    void confirmOrderTest() { // TODO: implement this test
    }

    @Test
    void cancelOrderTest() { // TODO: implement this test
    }

    @Test
    void getOrderTest() {
        Long id = 1L;
        var order = ordersCheckoutService.getOrder(id);
        assertNotNull(order);
    }

    @Test
    void sharedConfigClockIsFixedTest() {
        org.junit.jupiter.api.Assertions.assertEquals(
                Instant.parse("2026-10-14T10:00:00Z"), context.clock().instant());
    }

    @Test
    void businessIdHasPrefixAndUuidTest() {
        var id = com.arcadiaeditions.common.BusinessIds.order();
        org.junit.jupiter.api.Assertions.assertTrue(id.startsWith("ORD-"));
        java.util.UUID.fromString(id.substring(4));
    }
}
