package com.arcadiaeditions.orders.checkout.config;

import com.arcadiaeditions.config.TestDataLoader;
import com.arcadiaeditions.orders.checkout.core.application.*;
import com.arcadiaeditions.orders.checkout.core.application.mappers.*;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import com.arcadiaeditions.orders.checkout.infrastructure.events.*;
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

    private final com.arcadiaeditions.catalog.inventory.config.ServicesInMemoryConfig inventoryContext =
            new com.arcadiaeditions.catalog.inventory.config.ServicesInMemoryConfig();

    /** The in-memory catalog.inventory context behind InventoryService (called by startOrderCheckout). */
    public com.arcadiaeditions.catalog.inventory.config.ServicesInMemoryConfig inventoryContext() {
        return inventoryContext;
    }

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    protected final OrdersCheckoutService ordersCheckoutService = new OrdersCheckoutServiceImpl(
            orderRepository(),
            Mappers.getMapper(OrdersCheckoutServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class),
            inventoryContext.inventoryService(),
            clock);

    public OrdersCheckoutService ordersCheckoutService() {
        return ordersCheckoutService;
    }

    static List<Order> _orders;

    public void reloadTestData() {

        var testDataLoader = new TestDataLoader(List.of(Order.class, OrderItem.class, ShippingAddress.class));
        var orders = _orders != null ? _orders : testDataLoader.loadCollectionTestDataAsObjects(Order.class);
        orderRepository().deleteAll();
        orderRepository().saveAll(orders);
        eventPublisher.getEvents().clear();
        inventoryContext.reloadTestData();
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}
