package com.arcadiaeditions.fulfillment.shipping.config;

import com.arcadiaeditions.config.TestDataLoader;
import com.arcadiaeditions.fulfillment.shipping.*;
import com.arcadiaeditions.fulfillment.shipping.domain.*;
import com.arcadiaeditions.fulfillment.shipping.events.*;
import com.arcadiaeditions.fulfillment.shipping.mappers.*;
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
    private final FulfillmentDecision fulfillmentDecision =
            new com.arcadiaeditions.fulfillment.shipping.provider.StandInFulfillmentDecision();
    protected final FulfillmentShippingService fulfillmentShippingService = new FulfillmentShippingServiceImpl(
            fulfillmentRepository(),
            Mappers.getMapper(FulfillmentShippingServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class),
            fulfillmentDecision,
            clock);

    public FulfillmentShippingService fulfillmentShippingService() {
        return fulfillmentShippingService;
    }

    public FulfillmentDecision fulfillmentDecision() {
        return fulfillmentDecision;
    }

    static List<Fulfillment> _fulfillments;

    public void reloadTestData() {

        var testDataLoader =
                new TestDataLoader(List.of(Fulfillment.class, ShippingAddress.class, FulfillmentItem.class));
        var fulfillments = _fulfillments != null
                ? _fulfillments
                : testDataLoader.loadCollectionTestDataAsObjects(Fulfillment.class);
        fulfillmentRepository().deleteAll();
        fulfillmentRepository().saveAll(fulfillments);
        eventPublisher.getEvents().clear();
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}
