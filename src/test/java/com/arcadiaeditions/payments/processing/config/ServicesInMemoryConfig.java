package com.arcadiaeditions.payments.processing.config;

import com.arcadiaeditions.config.TestDataLoader;
import com.arcadiaeditions.payments.processing.adapter.driven.event.*;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.application.service.*;
import com.arcadiaeditions.payments.processing.application.service.mapper.*;
import com.arcadiaeditions.payments.processing.domain.*;
import java.time.Clock;
import java.util.List;
import org.mapstruct.factory.Mappers;

/**
 * In-memory services. Constructed the same way the CDI beans are, without a container.
 */
public class ServicesInMemoryConfig extends RepositoriesInMemoryConfig {

    private final Clock clock = com.arcadiaeditions.common.TestClock.fixed();

    public Clock clock() {
        return clock;
    }

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    protected final PaymentsProcessingService paymentsProcessingService = new PaymentsProcessingServiceImpl(
            paymentRepository(),
            Mappers.getMapper(PaymentsProcessingServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class));

    public PaymentsProcessingService paymentsProcessingService() {
        return paymentsProcessingService;
    }

    static List<Payment> _payments;

    public void reloadTestData() {

        var testDataLoader = new TestDataLoader(List.of(Payment.class));
        var payments = _payments != null ? _payments : testDataLoader.loadCollectionTestDataAsObjects(Payment.class);
        paymentRepository().deleteAll();
        paymentRepository().saveAll(payments);
        eventPublisher.getEvents().clear();
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}
