package com.arcadiaeditions.payments.processing.application.port.driven.jpa;

import com.arcadiaeditions.payments.processing.domain.*;
import java.util.List;
import java.util.Optional;

/**
 * Outbound repository port for the Payment entity.
 */
public interface PaymentRepository {

    Payment save(Payment entity);

    List<Payment> saveAll(List<Payment> entities);

    Payment findById(Long id);

    void deleteById(Long id);

    void delete(Payment entity);

    List<Payment> findAll();

    List<Payment> findAll(int page, int size);

    /** One Payment per order (Payment.orderId is unique). */
    Optional<Payment> findByOrderId(String orderId);
}
