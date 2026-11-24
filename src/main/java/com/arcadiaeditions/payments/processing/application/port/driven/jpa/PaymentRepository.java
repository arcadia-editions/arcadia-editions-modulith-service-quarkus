package com.arcadiaeditions.payments.processing.application.port.driven.jpa;

import com.arcadiaeditions.payments.processing.domain.*;
import java.util.List;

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
}
