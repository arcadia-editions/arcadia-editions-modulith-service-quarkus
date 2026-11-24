package com.arcadiaeditions.payments.processing.adapter.driven.jpa;

import com.arcadiaeditions.common.BaseRepositoryIntegrationTest;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.PaymentRepository;
import com.arcadiaeditions.payments.processing.domain.*;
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
public class PaymentRepositoryIntegrationTest extends BaseRepositoryIntegrationTest {

    @Inject
    EntityManager entityManager;

    @Inject
    PaymentRepository paymentRepository;

    @Test
    void findAllTest() {
        var results = paymentRepository.findAll();
        Assertions.assertFalse(results.isEmpty());
    }

    @Test
    void findByIdTest() {
        var id = 1L;
        var payment = paymentRepository.findById(id);
        if (payment == null) {
            throw new java.util.NoSuchElementException("Payment not found with id: " + id);
        }
        Assertions.assertNotNull(payment.getId());
        Assertions.assertNotNull(payment.getVersion());
    }

    @Test
    void saveTest() {
        var payment = new Payment();
        payment.setOrderId("");
        payment.setCustomerId("");
        payment.setPaymentMethodId("");
        payment.setCustomerEmail("");
        payment.setAmount(BigDecimal.valueOf(0));
        payment.setCurrency("");
        payment.setStatus(PaymentStatus.values()[0]);
        payment.setProviderReference("");
        payment.setAttemptCount(0);
        payment.setAuthorizedAt(Instant.now());
        payment.setDeclinedAt(Instant.now());
        payment.setFailedAt(Instant.now());
        payment.setCapturedAt(Instant.now());
        payment.setVoidedAt(Instant.now());
        payment.setVoidFailedAt(Instant.now());
        payment.setFailureReason("");

        var created = paymentRepository.save(payment);

        entityManager.flush();
        entityManager.refresh(created);
        Assertions.assertNotNull(created.getId());
        Assertions.assertNotNull(created.getVersion());
    }

    @Test
    void updateTest() {
        var id = 1L;
        var payment = paymentRepository.findById(id);
        if (payment == null) {
            throw new java.util.NoSuchElementException("Payment not found with id: " + id);
        }
        payment.setOrderId("");
        payment.setCustomerId("");
        payment.setPaymentMethodId("");
        payment.setCustomerEmail("");
        payment.setAmount(BigDecimal.valueOf(0));
        payment.setCurrency("");
        payment.setStatus(PaymentStatus.values()[0]);
        payment.setProviderReference("");
        payment.setAttemptCount(0);
        payment.setAuthorizedAt(Instant.now());
        payment.setDeclinedAt(Instant.now());
        payment.setFailedAt(Instant.now());
        payment.setCapturedAt(Instant.now());
        payment.setVoidedAt(Instant.now());
        payment.setVoidFailedAt(Instant.now());
        payment.setFailureReason("");

        var updated = paymentRepository.save(payment);
        Assertions.assertEquals("", updated.getOrderId());
        Assertions.assertEquals("", updated.getCustomerId());
        Assertions.assertEquals("", updated.getPaymentMethodId());
        Assertions.assertEquals("", updated.getCustomerEmail());
        Assertions.assertEquals(BigDecimal.valueOf(0), updated.getAmount());
        Assertions.assertEquals("", updated.getCurrency());
        Assertions.assertEquals(PaymentStatus.values()[0], updated.getStatus());
        Assertions.assertEquals("", updated.getProviderReference());
        Assertions.assertEquals(0, updated.getAttemptCount());
        Assertions.assertEquals(Instant.now(), updated.getAuthorizedAt());
        Assertions.assertEquals(Instant.now(), updated.getDeclinedAt());
        Assertions.assertEquals(Instant.now(), updated.getFailedAt());
        Assertions.assertEquals(Instant.now(), updated.getCapturedAt());
        Assertions.assertEquals(Instant.now(), updated.getVoidedAt());
        Assertions.assertEquals(Instant.now(), updated.getVoidFailedAt());
        Assertions.assertEquals("", updated.getFailureReason());
    }

    @Test
    void deleteTest() {
        var id = 1L;
        paymentRepository.deleteById(id);
        var notFound = paymentRepository.findById(id);
        Assertions.assertNull(notFound);
    }
}
