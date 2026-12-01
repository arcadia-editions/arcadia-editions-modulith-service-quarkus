package com.arcadiaeditions.catalog.inventory.config;

import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.events.*;
import com.arcadiaeditions.catalog.inventory.service.*;
import com.arcadiaeditions.catalog.inventory.service.impl.*;
import com.arcadiaeditions.catalog.inventory.service.impl.mappers.*;
import com.arcadiaeditions.config.TestDataLoader;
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

    private final com.arcadiaeditions.payments.processing.config.ServicesInMemoryConfig paymentsContext =
            new com.arcadiaeditions.payments.processing.config.ServicesInMemoryConfig();

    /** The in-memory payments.processing context behind getPaymentStatus (called by expireReservation). */
    public com.arcadiaeditions.payments.processing.config.ServicesInMemoryConfig paymentsContext() {
        return paymentsContext;
    }

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    protected final InventoryService inventoryService = new InventoryServiceImpl(
            stockReservationRepository(),
            inventoryPositionRepository(),
            clock,
            com.arcadiaeditions.common.TestFlowProperties.defaults(),
            Mappers.getMapper(InventoryServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class),
            paymentsContext.paymentsProcessingService());
    protected final InventoryBackofficeService inventoryBackofficeService = new InventoryBackofficeServiceImpl(
            inventoryPositionRepository(),
            Mappers.getMapper(InventoryBackofficeServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class));

    public InventoryService inventoryService() {
        return inventoryService;
    }

    public InventoryBackofficeService inventoryBackofficeService() {
        return inventoryBackofficeService;
    }

    static List<StockReservation> _stockReservations;
    static List<InventoryPosition> _inventoryPositions;

    public void reloadTestData() {

        var testDataLoader = new TestDataLoader(List.of(StockReservation.class, InventoryPosition.class));
        var stockReservations = _stockReservations != null
                ? _stockReservations
                : testDataLoader.loadCollectionTestDataAsObjects(StockReservation.class);
        stockReservationRepository().deleteAll();
        stockReservationRepository().saveAll(stockReservations);
        var inventoryPositions = _inventoryPositions != null
                ? _inventoryPositions
                : testDataLoader.loadCollectionTestDataAsObjects(InventoryPosition.class);
        inventoryPositionRepository().deleteAll();
        inventoryPositionRepository().saveAll(inventoryPositions);
        eventPublisher.getEvents().clear();
        paymentsContext.reloadTestData();
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}
