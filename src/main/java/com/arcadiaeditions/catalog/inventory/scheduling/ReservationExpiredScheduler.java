package com.arcadiaeditions.catalog.inventory.scheduling;

import com.arcadiaeditions.catalog.inventory.domain.ReservationStatus;
import com.arcadiaeditions.catalog.inventory.domain.StockReservation;
import com.arcadiaeditions.catalog.inventory.repository.jpa.StockReservationRepository;
import com.arcadiaeditions.catalog.inventory.service.InventoryService;
import com.arcadiaeditions.catalog.inventory.service.dtos.ExpireReservationInput;
import com.arcadiaeditions.common.Transactions;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ReservationExpired timer (place-order-flow.zfl: {@code @actor(Scheduler) @time("10 minutes after OrderCreated")}):
 * polls RESERVED reservations whose expiresAt has passed by the injected Clock and runs expireReservation once per
 * order, each in its own transaction.
 *
 * <p>Interval: {@code arcadia.timers.reservation-expired.every} (FlowProperties.timers(), 30s); {@code off} in the
 * test profile, where tests call {@link #expireDueReservations()} directly.
 */
@ApplicationScoped
@org.jmolecules.architecture.layered.InterfaceLayer
public class ReservationExpiredScheduler {

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final StockReservationRepository stockReservationRepository;
    private final InventoryService inventoryService;
    private final Transactions transactions;
    private final Clock clock;

    @Inject
    public ReservationExpiredScheduler(
            StockReservationRepository stockReservationRepository,
            InventoryService inventoryService,
            Transactions transactions,
            Clock clock) {
        this.stockReservationRepository = stockReservationRepository;
        this.inventoryService = inventoryService;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Scheduled(
            identity = "reservation-expired",
            every = "${arcadia.timers.reservation-expired.every}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void onTimer() {
        expireDueReservations();
    }

    /**
     * Fires ReservationExpired for every order with a RESERVED reservation at or past its deadline. A failure on one
     * order is logged and the next run retries it; the other orders go on.
     *
     * @return the orderIds expireReservation ran for, sorted
     */
    public List<String> expireDueReservations() {
        var now = clock.instant();
        List<String> orderIds = transactions.requiringNew(() -> stockReservationRepository
                .findByStatusAndExpiresAtLessThanEqual(ReservationStatus.RESERVED, now)
                .stream()
                .map(StockReservation::getOrderId)
                .distinct()
                .sorted()
                .toList());
        for (var orderId : orderIds) {
            log.debug("ReservationExpired: expireReservation {}", orderId);
            try {
                transactions.requiringNew(
                        () -> inventoryService.expireReservation(new ExpireReservationInput().setOrderId(orderId)));
            } catch (RuntimeException e) {
                log.error("ReservationExpired: expireReservation {} failed, retried next run", orderId, e);
            }
        }
        return orderIds;
    }
}
