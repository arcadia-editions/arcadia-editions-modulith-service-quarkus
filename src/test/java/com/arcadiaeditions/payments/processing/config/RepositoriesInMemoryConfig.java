package com.arcadiaeditions.payments.processing.config;

import com.arcadiaeditions.payments.processing.adapter.driven.jpa.inmemory.*;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.*;

public class RepositoriesInMemoryConfig {

    protected final PaymentRepositoryInMemory paymentRepository = new PaymentRepositoryInMemory();

    public PaymentRepositoryInMemory paymentRepository() {
        return paymentRepository;
    }
}
