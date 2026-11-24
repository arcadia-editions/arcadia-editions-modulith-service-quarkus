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
              "currency" : "currency-w7nl8p4fdf2q4gva",
              "items" : [ {
                "sku" : "sku-aaauz3s0edk69nkjte",
                "quantity" : 73,
                "unitPrice" : 95
              } ],
              "shippingAddress" : {
                "name" : "name-fboowjscm6brbqf4s5",
                "line1" : "line1-xwiwj4i7",
                "line2" : "line2-87pnzb9qwkngufgnpbtv",
                "city" : "Cherritown",
                "region" : "region-pv02p48objhf77dgo4p",
                "postalCode" : "postalCode-tmdydadnkx0wf7t",
                "country" : "Guinea-Bissau"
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
              "customerId" : "customerId-4eai42",
              "customerEmail" : "timika.swaniawski@gmail.co",
              "paymentMethodId" : "paymentMethodId-2fla9urriu",
              "currency" : "currency-ecl1jpr84zb9dsyvo",
              "items" : [ {
                "sku" : "sku-w1r2oemfbhie7ui7b",
                "quantity" : 97,
                "unitPrice" : 28
              } ],
              "shippingAddress" : {
                "name" : "name-sj0hsak4mxma07sb09ewf",
                "line1" : "line1-jmdn0scpk9",
                "line2" : "line2-t71b50cth",
                "city" : "West Nada",
                "region" : "region-oyqn93aubawsc9lcy23",
                "postalCode" : "postalCode-skxawm30428mq31",
                "country" : "Kiribati"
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
        Assertions.assertEquals(409, httpResponse.statusCode());

        }

        /**
         * Test: getOrder for OK.
         */
        @Test
        void testGetOrder_200() throws Exception {
        var id = "";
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
        var id = "";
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

}
