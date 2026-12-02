package com.arcadiaeditions.catalog.inventory.scheduling;

import com.arcadiaeditions.catalog.inventory.config.ServicesInMemoryConfig;
import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.domain.events.StockReleased;
import com.arcadiaeditions.catalog.inventory.service.InventoryService;
import com.arcadiaeditions.catalog.inventory.service.dtos.ExpireReservationInput;
import com.arcadiaeditions.common.TestFlowProperties;
import com.arcadiaeditions.common.Transactions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * ReservationExpired timer (place-order-flow.zfl: @actor(Scheduler) @time("10 minutes after OrderCreated")),
 * triggered directly: the @Scheduled trigger is off in the test profile.
 */
public class ReservationExpiredSchedulerTest {

    final ServicesInMemoryConfig context = new ServicesInMemoryConfig();

    @BeforeEach
    void setUp() {
        context.reloadTestData();
    }

    private ReservationExpiredScheduler scheduler(InventoryService inventoryService) {
        return new ReservationExpiredScheduler(
                context.stockReservationRepository(),
                inventoryService,
                new Transactions(),
                context.clock(),
                TestFlowProperties.defaults());
    }

    private List<StockReservation> reservationsOf(String orderId) {
        return context.stockReservationRepository().findByOrderId(orderId);
    }

    @Test
    void expireDueReservationsTest() {
        // fixtures: ORD-027 and ORD-028 RESERVED past deadline (09:55:27 / 09:55:28, now 10:00);
        // ORD-027 has no payment, ORD-028 has one AUTHORIZATION_REQUESTED; every other RESERVED line expires later
        var orderIds = scheduler(context.inventoryService()).expireDueReservations();

        Assertions.assertEquals(List.of("ORD-027", "ORD-028"), orderIds);

        var released = reservationsOf("ORD-027").get(0);
        Assertions.assertEquals(ReservationStatus.RELEASED, released.getStatus());
        Assertions.assertEquals(StockReleaseReason.RESERVATION_EXPIRED, released.getReleaseReason());
        Assertions.assertEquals(context.clock().instant(), released.getReleasedAt());

        Assertions.assertEquals(ReservationStatus.RESERVED, reservationsOf("ORD-028").get(0).getStatus());
        Assertions.assertEquals(ReservationStatus.RESERVED, reservationsOf("ORD-002").get(0).getStatus());

        var events = context.eventPublisher().getEvents();
        Assertions.assertEquals(1, events.size());
        Assertions.assertEquals("ORD-027", ((StockReleased) events.get(0)).getOrderId());
    }

    @Test
    void expireDueReservationsSecondRunIsNoOpTest() {
        scheduler(context.inventoryService()).expireDueReservations();
        context.eventPublisher().getEvents().clear();

        var orderIds = scheduler(context.inventoryService()).expireDueReservations();

        Assertions.assertEquals(List.of("ORD-028"), orderIds);
        Assertions.assertTrue(context.eventPublisher().getEvents().isEmpty());
    }

    @Test
    void expireDueReservationsFailureDoesNotStopOthersTest() {
        var calls = new ArrayList<String>();
        var delegate = context.inventoryService();
        var failingForOrd027 = (InventoryService) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {InventoryService.class}, (proxy, method, args) -> {
                    var orderId = ((ExpireReservationInput) args[0]).getOrderId();
                    calls.add(orderId);
                    if ("ORD-027".equals(orderId)) {
                        throw new IllegalStateException("boom");
                    }
                    return method.invoke(delegate, args);
                });

        var orderIds = scheduler(failingForOrd027).expireDueReservations();

        Assertions.assertEquals(List.of("ORD-027", "ORD-028"), orderIds);
        Assertions.assertEquals(List.of("ORD-027", "ORD-028"), calls);
        Assertions.assertEquals(ReservationStatus.RESERVED, reservationsOf("ORD-027").get(0).getStatus());
    }
}
