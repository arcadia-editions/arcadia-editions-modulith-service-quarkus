package com.arcadiaeditions.orders.checkout.adapters.web;

import com.arcadiaeditions.orders.checkout.adapters.web.dtos.*;
import com.arcadiaeditions.orders.checkout.adapters.web.mappers.*;
import com.arcadiaeditions.orders.checkout.config.ServicesInMemoryConfig;
import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Test resource for OrdersCheckoutApiController.
 */
public class OrdersCheckoutApiControllerTest {

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    private final OrdersCheckoutApiController controller = new OrdersCheckoutApiController(
            context.ordersCheckoutService(), Mappers.getMapper(OrdersCheckoutDTOsMapper.class));

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void startOrderCheckoutTest() {
        StartOrderCheckoutInputDTO reqBody = new StartOrderCheckoutInputDTO();
        reqBody.setCustomerId("aaa");
        reqBody.setCustomerEmail("aaa");
        reqBody.setPaymentMethodId("aaa");
        reqBody.setCurrency("aaa");
        reqBody.setItems(new java.util.ArrayList<>());
        reqBody.setShippingAddress(new ShippingAddressInputDTO());
        var response = controller.startOrderCheckout(reqBody);
        Assertions.assertEquals(201, response.getStatus());
    }

    @Test
    void getOrderTest() {
        Long id = 0L;
        var response = controller.getOrder(id);
        Assertions.assertNotNull(response);
    }
}
