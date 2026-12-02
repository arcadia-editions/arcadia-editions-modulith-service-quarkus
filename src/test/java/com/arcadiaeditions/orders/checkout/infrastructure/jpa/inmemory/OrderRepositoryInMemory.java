package com.arcadiaeditions.orders.checkout.infrastructure.jpa.inmemory;

import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.outbound.jpa.OrderRepository;

public class OrderRepositoryInMemory extends InMemoryJpaRepository<Order, Long> implements OrderRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(Order entity) {
        return entity.getId();
    }

    @Override
    protected void setId(Order entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }

    @Override
    public java.util.Optional<Order> findByOrderId(String orderId) {
        return entities.values().stream()
                .filter(o -> orderId.equals(o.getOrderId()))
                .findFirst();
    }
}
