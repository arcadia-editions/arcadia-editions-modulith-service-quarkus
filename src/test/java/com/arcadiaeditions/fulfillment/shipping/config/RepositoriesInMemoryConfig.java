package com.arcadiaeditions.fulfillment.shipping.config;

import com.arcadiaeditions.fulfillment.shipping.*;
import com.arcadiaeditions.fulfillment.shipping.inmemory.*;

public class RepositoriesInMemoryConfig {

    protected final FulfillmentRepositoryInMemory fulfillmentRepository = new FulfillmentRepositoryInMemory();

    public FulfillmentRepositoryInMemory fulfillmentRepository() {
        return fulfillmentRepository;
    }
}
