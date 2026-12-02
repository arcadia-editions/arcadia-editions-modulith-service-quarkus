package com.arcadiaeditions.orders.checkout.adapters.web;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.orders.checkout.adapters.web.dtos.*;
import com.arcadiaeditions.orders.checkout.adapters.web.mappers.*;
import com.arcadiaeditions.orders.checkout.config.ServicesInMemoryConfig;
import com.arcadiaeditions.orders.checkout.core.domain.Order;
import com.arcadiaeditions.orders.checkout.core.domain.OrderStatus;
import com.arcadiaeditions.orders.checkout.core.domain.OrderTransitions;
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
            context.ordersCheckoutService(),
            new OrdersCheckoutDTOsMapperImpl(Mappers.getMapper(BaseMapper.class)));

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    @Test
    void startOrderCheckoutTest() {
        StartOrderCheckoutInputDTO reqBody = new StartOrderCheckoutInputDTO();
        reqBody.setCustomerId("CUS-NEW");
        reqBody.setCustomerEmail("new@example.com");
        reqBody.setPaymentMethodId("pm_ok");
        reqBody.setCurrency("EUR");
        var item = new OrderItemInputDTO();
        item.setSku("SKU-001");
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("20.00"));
        reqBody.setItems(new java.util.ArrayList<>(List.of(item)));
        var address = new ShippingAddressInputDTO();
        address.setName("Ada");
        address.setLine1("Calle 1");
        address.setCity("Madrid");
        address.setPostalCode("28001");
        address.setCountry("ES");
        reqBody.setShippingAddress(address);
        var response = controller.startOrderCheckout(reqBody);
        Assertions.assertEquals(201, response.getStatus());
        var body = (OrderDTO) response.getEntity();
        Assertions.assertTrue(body.getOrderId().startsWith("ORD-"));
        Assertions.assertEquals(new BigDecimal("20.00"), body.getTotalAmount());
    }

    @Test
    void getOrderTest() {
        Long id = 0L;
        var response = controller.getOrder(id);
        Assertions.assertNotNull(response);
    }

    @Test
    void noSuchElementIsProblemDetail404() {
        var response = new NoSuchElementExceptionMapper()
                .toResponse(new NoSuchElementException("Order 999 not found"));
        assertProblem(response, 404, "Order 999 not found");
    }

    @Test
    void invalidStateTransitionIsProblemDetail409() {
        var order = new Order();
        order.setId(1L);
        order.setStatus(OrderStatus.CANCELLED);
        var thrown = Assertions.assertThrows(
                OrderTransitions.InvalidStateTransitionException.class,
                () -> OrderTransitions.ensureCanConfirmOrder(order));
        var response = new InvalidStateTransitionExceptionMapper().toResponse(thrown);
        assertProblem(response, 409, null);
        Assertions.assertTrue(((ProblemDetail) response.getEntity()).getDetail().contains("confirmOrder"));
    }

    @Test
    void foreignInvalidStateTransitionIsProblemDetail409() {
        class InvalidStateTransitionException extends IllegalStateException {
            InvalidStateTransitionException(String message) {
                super(message);
            }
        }
        var response = new InvalidStateTransitionExceptionMapper()
                .toResponse(new InvalidStateTransitionException("operation 'cancelOrder' not allowed"));
        assertProblem(response, 409, "operation 'cancelOrder' not allowed");
    }

    @Test
    void otherIllegalStateIsProblemDetail500() {
        var response = new InvalidStateTransitionExceptionMapper()
                .toResponse(new IllegalStateException("boom"));
        assertProblem(response, 500, "Internal error");
    }

    private static void assertProblem(jakarta.ws.rs.core.Response response, int status, String detail) {
        Assertions.assertEquals(status, response.getStatus());
        Assertions.assertEquals(ProblemDetail.MEDIA_TYPE, response.getMediaType().toString());
        var body = (ProblemDetail) response.getEntity();
        Assertions.assertEquals(status, body.getStatus());
        if (detail != null) {
            Assertions.assertEquals(detail, body.getDetail());
        }
    }
}
