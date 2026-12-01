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

    /** FlowProperties with the ZFL defaults. */
    public static com.arcadiaeditions.common.FlowProperties flowProperties() {
        return new com.arcadiaeditions.common.FlowProperties() {
            @Override
            public Payments payments() {
                return new Payments() {
                    @Override
                    public int maxAttempts() {
                        return 3;
                    }

                    @Override
                    public Retry retry() {
                        return new Retry() {
                            @Override
                            public java.time.Duration firstBackoff() {
                                return java.time.Duration.ofSeconds(5);
                            }

                            @Override
                            public java.time.Duration secondBackoff() {
                                return java.time.Duration.ofSeconds(15);
                            }
                        };
                    }

                    @Override
                    public Processor processor() {
                        return () -> java.time.Duration.ofSeconds(30);
                    }
                };
            }

            @Override
            public Reservation reservation() {
                return () -> java.time.Duration.ofMinutes(10);
            }
        };
    }

    public Clock clock() {
        return clock;
    }

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    protected final InventoryService inventoryService = new InventoryServiceImpl(
            stockReservationRepository(),
            inventoryPositionRepository(),
            clock,
            flowProperties(),
            Mappers.getMapper(InventoryServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class));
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
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}
