package com.arcadiaeditions.fulfillment.shipping.inmemory;

import com.arcadiaeditions.fulfillment.shipping.FulfillmentRepository;
import com.arcadiaeditions.fulfillment.shipping.domain.*;

public class FulfillmentRepositoryInMemory extends InMemoryJpaRepository<Fulfillment, Long>
        implements FulfillmentRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(Fulfillment entity) {
        return entity.getId();
    }

    @Override
    protected void setId(Fulfillment entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }
}
