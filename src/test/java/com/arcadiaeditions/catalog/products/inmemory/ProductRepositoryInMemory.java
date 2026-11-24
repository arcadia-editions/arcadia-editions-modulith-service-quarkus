package com.arcadiaeditions.catalog.products.inmemory;

import com.arcadiaeditions.catalog.products.ProductRepository;
import com.arcadiaeditions.catalog.products.domain.*;

public class ProductRepositoryInMemory extends InMemoryJpaRepository<Product, Long> implements ProductRepository {

    private long sequence = 1;

    @Override
    protected Long idOf(Product entity) {
        return entity.getId();
    }

    @Override
    protected void setId(Product entity, Long id) {
        entity.setId(id);
    }

    @Override
    protected Long newId() {
        long next = sequence++;

        return next;
    }
}
