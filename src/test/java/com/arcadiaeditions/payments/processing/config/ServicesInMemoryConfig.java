package com.arcadiaeditions.payments.processing.config;

import com.arcadiaeditions.config.TestDataLoader;
import com.arcadiaeditions.payments.processing.adapter.driven.event.*;
import com.arcadiaeditions.payments.processing.adapter.driven.provider.StandInPaymentProvider;
import com.arcadiaeditions.payments.processing.application.port.driven.provider.PaymentProvider;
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
    private final PaymentProvider paymentProvider = new StandInPaymentProvider();
    protected final PaymentsProcessingService paymentsProcessingService =
            paymentsProcessingService(paymentProvider, com.arcadiaeditions.common.TestFlowProperties.defaults());

    public PaymentsProcessingService paymentsProcessingService() {
        return paymentsProcessingService;
    }

    /** Another service over the same repository and event publisher, with its own processor and limits. */
    public PaymentsProcessingService paymentsProcessingService(
            PaymentProvider paymentProvider, com.arcadiaeditions.common.FlowProperties flowProperties) {
        return new PaymentsProcessingServiceImpl(
                paymentRepository(),
                Mappers.getMapper(PaymentsProcessingServiceMapper.class),
                eventPublisher,
                Mappers.getMapper(EventsMapper.class),
                paymentProvider,
                clock,
                flowProperties,
                new com.arcadiaeditions.common.Transactions());
    }

    public PaymentProvider paymentProvider() {
        return paymentProvider;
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
