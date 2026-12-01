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

    private final InMemoryEventPublisher eventPublisher = new InMemoryEventPublisher();
    protected final InventoryService inventoryService = new InventoryServiceImpl(
            stockReservationRepository(),
            inventoryPositionRepository(),
            clock,
            com.arcadiaeditions.common.TestFlowProperties.defaults(),
            Mappers.getMapper(InventoryServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class),
            paymentsStub());
    protected final InventoryBackofficeService inventoryBackofficeService = new InventoryBackofficeServiceImpl(
            inventoryPositionRepository(),
            Mappers.getMapper(InventoryBackofficeServiceMapper.class),
            eventPublisher,
            Mappers.getMapper(EventsMapper.class));

    /** orders whose payment has started (Payment fixtures of data.sql: ORD-002, ORD-028). */
    private static final java.util.Set<String> ORDERS_WITH_PAYMENT = new java.util.HashSet<>();

    public java.util.Set<String> ordersWithPayment() {
        return ORDERS_WITH_PAYMENT;
    }

    /** payments.getPaymentStatus stand-in: STARTED when the order is in ordersWithPayment(), else NO_PAYMENT. */
    private static com.arcadiaeditions.payments.processing.application.port.driving.PaymentsProcessingService paymentsStub() {
        return (com.arcadiaeditions.payments.processing.application.port.driving.PaymentsProcessingService) java.lang.reflect.Proxy.newProxyInstance(
                ServicesInMemoryConfig.class.getClassLoader(), new Class<?>[] {com.arcadiaeditions.payments.processing.application.port.driving.PaymentsProcessingService.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getPaymentStatus")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    var orderId = ((com.arcadiaeditions.payments.processing.application.port.driving.dto.GetPaymentStatusInput) args[0]).getOrderId();
                    var started = ORDERS_WITH_PAYMENT.contains(orderId);
                    return new com.arcadiaeditions.payments.processing.application.port.driving.dto.GetPaymentStatusResult()
                            .setOutcome(started
                                    ? com.arcadiaeditions.payments.processing.domain.GetPaymentStatusOutcome.STARTED
                                    : com.arcadiaeditions.payments.processing.domain.GetPaymentStatusOutcome.NO_PAYMENT);
                });
    }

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
        ORDERS_WITH_PAYMENT.clear();
        ORDERS_WITH_PAYMENT.addAll(List.of("ORD-002", "ORD-028"));
    }

    public InMemoryEventPublisher eventPublisher() {
        return eventPublisher;
    }
}
