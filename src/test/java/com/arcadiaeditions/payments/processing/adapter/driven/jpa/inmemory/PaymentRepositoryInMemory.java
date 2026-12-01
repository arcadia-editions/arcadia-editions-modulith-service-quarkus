package com.arcadiaeditions.payments.processing.adapter.driven.jpa.inmemory;

import com.arcadiaeditions.payments.processing.application.port.driven.jpa.PaymentRepository;
import com.arcadiaeditions.payments.processing.domain.*;

public class PaymentRepositoryInMemory extends InMemoryJpaRepository<Payment, Long> implements PaymentRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(Payment entity) {
        return entity.getId();
    }

    @Override
    protected void setId(Payment entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }

    @Override
    public java.util.Optional<Payment> findByOrderId(String orderId) {
        return entities.values().stream()
                .filter(p -> java.util.Objects.equals(orderId, p.getOrderId()))
                .findFirst();
    }
}
