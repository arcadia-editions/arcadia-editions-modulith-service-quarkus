package com.arcadiaeditions.orders.checkout.config;

import com.arcadiaeditions.orders.checkout.core.outbound.jpa.*;
import com.arcadiaeditions.orders.checkout.infrastructure.jpa.inmemory.*;

public class RepositoriesInMemoryConfig {

    protected final OrderRepositoryInMemory orderRepository = new OrderRepositoryInMemory();

    public OrderRepositoryInMemory orderRepository() {
        return orderRepository;
    }
}
