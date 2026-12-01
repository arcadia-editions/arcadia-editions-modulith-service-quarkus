package com.arcadiaeditions.orders.checkout.adapters.web;

import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import com.arcadiaeditions.common.BaseQuarkusHttpTest;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * HTTP tests for OrdersCheckoutApiController.
 */
@QuarkusTest
@TestHTTPEndpoint(OrdersCheckoutApiController.class)
public class OrdersCheckoutApiIntegrationTest extends BaseQuarkusHttpTest {

    @TestHTTPResource
    URI endpoint;

    @jakarta.inject.Inject
    com.arcadiaeditions.orders.checkout.core.outbound.jpa.OrderRepository orderRepository;

    @jakarta.inject.Inject
    com.arcadiaeditions.notifications.consumer.repository.jpa.NotificationRepository notificationRepository;



        /**
         * Test: Persists the Order only on OrderCreated; StockUnavailable answers 409 and persists nothing (P-03 A). for OK.
         */
        @Test
        void testStartOrderCheckout_201() throws Exception {
        var requestBody = """
            {
              "customerId" : "customerId-agcofhzocmx1blz",
              "customerEmail" : "javier.shanahan@hotmail.co",
              "paymentMethodId" : "paymentMethodId-d2ofoei",
              "currency" : "EUR",
              "items" : [ {
                "sku" : "SKU-001",
                "quantity" : 1,
                "unitPrice" : 95
              } ],
              "shippingAddress" : {
                "name" : "name-fboowjscm6brbqf4s5",
                "line1" : "line1-xwiwj4i7",
                "line2" : "line2-87pnzb9qwkngufgnpbtv",
                "city" : "Cherritown",
                "region" : "region-pv02p48objhf77dgo4p",
                "postalCode" : "postalCode-tmdydadnkx0wf7t",
                "country" : "ES"
              }
            }
        """;
                var path = "/orders/start-checkout";
        var httpResponse = httpClient.send(
            java.net.http.HttpRequest.newBuilder()
                .uri(resourceUri(endpoint, path))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .method("POST", java.net.http.HttpRequest.BodyPublishers.ofString(requestBody))
                .build(),
            java.net.http.HttpResponse.BodyHandlers.ofString()
        );
        Assertions.assertEquals(201, httpResponse.statusCode());

        }

        /**
         * Test: Persists the Order only on OrderCreated; StockUnavailable answers 409 and persists nothing (P-03 A). for Invalid request.
         */
        @Test
        void testStartOrderCheckout_400() throws Exception {
        var requestBody = """
            {
              "customerId" : "customerId-uyzu2bjlfvpi4zk",
              "customerEmail" : "vella.mann@yahoo.com",
              "paymentMethodId" : "paymentMethodId-psv83t",
              "currency" : "currency-rg3s7zwnk71kh8m28",
              "items" : [ {
                "sku" : "sku-y7bz9z8hj3vv6jfcisys17",
                "quantity" : 86,
                "unitPrice" : 74
              } ],
              "shippingAddress" : {
                "name" : "name-e2",
                "line1" : "line1-j5lmm662v",
                "line2" : "line2-of1859kp877",
                "city" : "South Katherineview",
                "region" : "region-47xrngqk3rzvvti7m",
                "postalCode" : "postalCode-g6a9mry4tlzaeou",
                "country" : "Fiji"
              }
            }
        """;
                var path = "/orders/start-checkout";
        var httpResponse = httpClient.send(
            java.net.http.HttpRequest.newBuilder()
                .uri(resourceUri(endpoint, path))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .method("POST", java.net.http.HttpRequest.BodyPublishers.ofString(requestBody))
                .build(),
            java.net.http.HttpResponse.BodyHandlers.ofString()
        );
        Assertions.assertEquals(400, httpResponse.statusCode());

        }

        /**
         * Test: Persists the Order only on OrderCreated; StockUnavailable answers 409 and persists nothing (P-03 A). for Stock unavailable; no Order persisted (P-03 A).
         */
        @Test
        void testStartOrderCheckout_409() throws Exception {
        var requestBody = """
            {
              "customerId" : "CUS-409",
              "customerEmail" : "stock.unavailable@example.com",
              "paymentMethodId" : "pm_ok",
              "currency" : "EUR",
              "items" : [ {
                "sku" : "SKU-001",
                "quantity" : 100,
                "unitPrice" : 28
              } ],
              "shippingAddress" : {
                "name" : "Ada",
                "line1" : "Calle 1",
                "city" : "Madrid",
                "postalCode" : "28001",
                "country" : "ES"
              }
            }
        """;
        var path = "/orders/start-checkout";
        var ordersBefore = orderRepository.findAll().size();
        var httpResponse = httpClient.send(
            java.net.http.HttpRequest.newBuilder()
                .uri(resourceUri(endpoint, path))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .method("POST", java.net.http.HttpRequest.BodyPublishers.ofString(requestBody))
                .build(),
            java.net.http.HttpResponse.BodyHandlers.ofString()
        );
        Assertions.assertEquals(409, httpResponse.statusCode());
        Assertions.assertTrue(httpResponse.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        var problem = new com.fasterxml.jackson.databind.ObjectMapper().readTree(httpResponse.body());
        Assertions.assertEquals(2, problem.size());
        var orderId = problem.get("orderId").asText();
        Assertions.assertTrue(orderId.startsWith("ORD-"));
        Assertions.assertEquals(1, problem.get("unavailableItems").size());
        var item = problem.get("unavailableItems").get(0);
        Assertions.assertEquals("SKU-001", item.get("sku").asText());
        Assertions.assertEquals(3, item.size());
        Assertions.assertEquals(100, item.get("requestedQuantity").asInt());
        // SKU-001 avail 9 at baseline, less what other tests of the class reserved
        Assertions.assertTrue(item.get("availableQuantity").asInt() <= 9);

        // nothing persisted
        Assertions.assertEquals(ordersBefore, orderRepository.findAll().size());

        // StockUnavailable still reaches the notification listener: the transaction committed (no rollback)
        var deadline = System.currentTimeMillis() + 10_000;
        java.util.Optional<com.arcadiaeditions.notifications.consumer.domain.Notification> notification =
            java.util.Optional.empty();
        while (notification.isEmpty() && System.currentTimeMillis() < deadline) {
            notification = notificationRepository.findByOrderIdAndType(
                orderId, com.arcadiaeditions.notifications.consumer.domain.NotificationType.STOCK_UNAVAILABLE);
            if (notification.isEmpty()) {
                Thread.sleep(100);
            }
        }
        Assertions.assertTrue(notification.isPresent(), "StockUnavailable notification not created");
        Assertions.assertEquals("stock.unavailable@example.com", notification.get().getRecipient());
        }

        /**
         * Test: getOrder for OK.
         */
        @Test
        void testGetOrder_200() throws Exception {
        var id = "1";
                var path = "/orders/{id}";
        path = path.replace("{" + "id" + "}", id);
        var httpResponse = httpClient.send(
            java.net.http.HttpRequest.newBuilder()
                .uri(resourceUri(endpoint, path))
                .header("Accept", "application/json")
                .method("GET", java.net.http.HttpRequest.BodyPublishers.noBody())
                .build(),
            java.net.http.HttpResponse.BodyHandlers.ofString()
        );
        Assertions.assertEquals(200, httpResponse.statusCode());

        }

        /**
         * Test: getOrder for Invalid request.
         */
        @Test
        void testGetOrder_400() throws Exception {
        var id = "not-a-number";
                var path = "/orders/{id}";
        path = path.replace("{" + "id" + "}", id);
        var httpResponse = httpClient.send(
            java.net.http.HttpRequest.newBuilder()
                .uri(resourceUri(endpoint, path))
                .header("Accept", "application/json")
                .method("GET", java.net.http.HttpRequest.BodyPublishers.noBody())
                .build(),
            java.net.http.HttpResponse.BodyHandlers.ofString()
        );
        Assertions.assertEquals(400, httpResponse.statusCode());

        }

        /**
         * Test: getOrder for an absent order.
         */
        @Test
        void testGetOrder_404() throws Exception {
        var path = "/orders/{id}".replace("{id}", "999999");
        var httpResponse = httpClient.send(
            java.net.http.HttpRequest.newBuilder()
                .uri(resourceUri(endpoint, path))
                .header("Accept", "application/json")
                .method("GET", java.net.http.HttpRequest.BodyPublishers.noBody())
                .build(),
            java.net.http.HttpResponse.BodyHandlers.ofString()
        );
        Assertions.assertEquals(404, httpResponse.statusCode());

        }

}
