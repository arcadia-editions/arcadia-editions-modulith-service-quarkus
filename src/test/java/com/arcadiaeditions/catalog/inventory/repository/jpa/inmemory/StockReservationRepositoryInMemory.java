package com.arcadiaeditions.catalog.inventory.repository.jpa.inmemory;

import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.StockReservationRepository;

public class StockReservationRepositoryInMemory extends InMemoryJpaRepository<StockReservation, Long>
        implements StockReservationRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(StockReservation entity) {
        return entity.getId();
    }

    @Override
    protected void setId(StockReservation entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }

    @Override
    public java.util.List<StockReservation> findByOrderId(String orderId) {
        return entities.values().stream()
                .filter(r -> orderId.equals(r.getOrderId()))
                .toList();
    }
}
