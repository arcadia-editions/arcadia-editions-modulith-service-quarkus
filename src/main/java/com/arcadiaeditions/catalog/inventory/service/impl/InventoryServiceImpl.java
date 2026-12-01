package com.arcadiaeditions.catalog.inventory.service.impl;

import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.common.BusinessIds;
import com.arcadiaeditions.catalog.inventory.domain.events.*;
import com.arcadiaeditions.catalog.inventory.events.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.*;
import com.arcadiaeditions.catalog.inventory.service.*;
import com.arcadiaeditions.catalog.inventory.service.dtos.*;
import com.arcadiaeditions.catalog.inventory.service.impl.mappers.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service implementation for managing [StockReservation].
 */
@ApplicationScoped
@Transactional
@org.jmolecules.architecture.layered.ApplicationLayer
public class InventoryServiceImpl implements InventoryService {

    private final StockReservationRepository stockReservationRepository;
    private final InventoryPositionRepository inventoryPositionRepository;
    private final Clock clock;
    private final com.arcadiaeditions.common.FlowProperties flowProperties;

    private final InventoryServiceMapper inventoryServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;
    private final com.arcadiaeditions.payments.processing.application.port.driving.PaymentsProcessingService
            paymentsProcessingService;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public InventoryServiceImpl(
            StockReservationRepository stockReservationRepository,
            InventoryPositionRepository inventoryPositionRepository,
            Clock clock,
            com.arcadiaeditions.common.FlowProperties flowProperties,
            InventoryServiceMapper inventoryServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper,
            com.arcadiaeditions.payments.processing.application.port.driving.PaymentsProcessingService
                    paymentsProcessingService) {

        this.stockReservationRepository = stockReservationRepository;
        this.inventoryPositionRepository = inventoryPositionRepository;
        this.clock = clock;
        this.flowProperties = flowProperties;

        this.inventoryServiceMapper = inventoryServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
        this.paymentsProcessingService = paymentsProcessingService;
    }

    @Override
    public ReserveStockResult reserveStock(ReserveStockInput input) {

        log.debug("Request reserveStock: {}", input);

        // sum repeated skus, lock one position per sku in sku order (stable lock order)
        var requested = new TreeMap<String, Integer>();
        input.getItems().forEach(item -> requested.merge(item.getSku(), item.getQuantity(), Integer::sum));
        var positions = new HashMap<String, InventoryPosition>();
        var unavailable = new StockUnavailableResult().setOrderId(input.getOrderId());
        for (var entry : requested.entrySet()) {
            var position = inventoryPositionRepository.findBySku(entry.getKey());
            int available = position.map(InventoryPosition::getAvailableQuantity).orElse(0);
            if (position.isEmpty() || available < entry.getValue()) {
                unavailable.addUnavailableItems(new StockUnavailableLine()
                        .setSku(entry.getKey())
                        .setRequestedQuantity(entry.getValue())
                        .setAvailableQuantity(available));
            } else {
                positions.put(entry.getKey(), position.get());
            }
        }
        if (!unavailable.getUnavailableItems().isEmpty()) {
            // all or nothing: no reservation, no counter change
            return new ReserveStockResult()
                    .setOutcome(ReserveStockOutcome.UNAVAILABLE)
                    .setUnavailable(unavailable);
        }

        var reservedAt = clock.instant();
        var expiresAt = reservedAt.plus(flowProperties.reservation().window());
        var reservations = input.getItems().stream()
                .map(item -> new StockReservation()
                        .setReservationId(BusinessIds.reservation())
                        .setOrderId(input.getOrderId())
                        .setSku(item.getSku())
                        .setQuantity(item.getQuantity())
                        .setStatus(ReservationStatus.RESERVED)
                        .setReservedAt(reservedAt)
                        .setExpiresAt(expiresAt))
                .toList();
        requested.forEach((sku, quantity) -> {
            var position = positions.get(sku);
            position.setAvailableQuantity(position.getAvailableQuantity() - quantity);
            position.setReservedQuantity(position.getReservedQuantity() + quantity);
            inventoryPositionRepository.save(position);
        });
        var saved = stockReservationRepository.saveAll(reservations);

        var reserved = new StockReservedResult().setOrderId(input.getOrderId()).setExpiresAt(expiresAt);
        saved.forEach(r -> reserved.addReservations(new StockReservedLine()
                .setReservationId(r.getReservationId())
                .setSku(r.getSku())
                .setQuantity(r.getQuantity())
                .setReservedAt(r.getReservedAt())));
        return new ReserveStockResult().setOutcome(ReserveStockOutcome.RESERVED).setReserved(reserved);
    }

    @Override
    public List<StockReservation> releaseStock(ReleaseStockInput input) {

        log.debug("Request releaseStock: {}", input);

        // only RESERVED or CONFIRMED reservations of the order; already RELEASED ones (redelivery) are left alone.
        // The order's lines are locked: release, expire and confirm of one order run one after the other
        var releasable = stockReservationRepository.findByOrderIdForUpdate(input.getOrderId()).stream()
                .filter(r -> r.getStatus() == ReservationStatus.RESERVED
                        || r.getStatus() == ReservationStatus.CONFIRMED)
                .toList();
        return release(
                input.getOrderId(), input.getReason(), releasable, StockReservationTransitions::ensureCanReleaseStock);
    }

    private List<StockReservation> release(
            String orderId,
            StockReleaseReason reason,
            List<StockReservation> releasable,
            java.util.function.Consumer<StockReservation> ensureCan) {
        if (releasable.isEmpty()) {
            return List.of();
        }
        releasable.forEach(ensureCan);

        var releasedAt = clock.instant();
        // back to available: RESERVED leaves reserved, CONFIRMED leaves sold
        var reservedBack = new TreeMap<String, Integer>();
        var soldBack = new TreeMap<String, Integer>();
        for (var reservation : releasable) {
            var counter = reservation.getStatus() == ReservationStatus.CONFIRMED ? soldBack : reservedBack;
            counter.merge(reservation.getSku(), reservation.getQuantity(), Integer::sum);
            reservation
                    .setStatus(ReservationStatus.RELEASED)
                    .setReleasedAt(releasedAt)
                    .setReleaseReason(reason);
        }
        // one position per sku, locked in sku order (stable lock order)
        var skus = new TreeSet<String>();
        skus.addAll(reservedBack.keySet());
        skus.addAll(soldBack.keySet());
        for (var sku : skus) {
            var position = inventoryPositionRepository
                    .findBySku(sku)
                    .orElseThrow(() -> new java.util.NoSuchElementException(
                            "InventoryPosition not found for sku " + sku));
            int fromReserved = reservedBack.getOrDefault(sku, 0);
            int fromSold = soldBack.getOrDefault(sku, 0);
            position.setAvailableQuantity(position.getAvailableQuantity() + fromReserved + fromSold);
            position.setReservedQuantity(position.getReservedQuantity() - fromReserved);
            position.setSoldQuantity(position.getSoldQuantity() - fromSold);
            inventoryPositionRepository.save(position);
        }
        var saved = stockReservationRepository.saveAll(releasable);

        // emit events: one StockReleased per order
        var event = new StockReleased()
                .setOrderId(orderId)
                .setReason(reason)
                .setReleasedAt(releasedAt);
        saved.forEach(r -> event.addItems(new StockReleasedItem()
                .setReservationId(r.getReservationId())
                .setSku(r.getSku())
                .setQuantity(r.getQuantity())));
        eventPublisher.onStockReleased(event);
        return saved;
    }

    @Override
    public List<StockReservation> expireReservation(ExpireReservationInput input) {

        log.debug("Request expireReservation: {}", input);

        // no-op, no event, when no line is RESERVED or the deadline has not passed (late/early fire); lines locked
        var now = clock.instant();
        var expired = stockReservationRepository.findByOrderIdForUpdate(input.getOrderId()).stream()
                .filter(r -> r.getStatus() == ReservationStatus.RESERVED)
                .filter(r -> !r.getExpiresAt().isAfter(now))
                .toList();
        if (expired.isEmpty()) {
            return List.of();
        }
        // only NO_PAYMENT releases; STARTED: payment owns the end
        var paymentStatus = paymentsProcessingService.getPaymentStatus(
                new com.arcadiaeditions.payments.processing.application.port.driving.dto.GetPaymentStatusInput().setOrderId(input.getOrderId()));
        if (paymentStatus.getOutcome() != com.arcadiaeditions.payments.processing.domain.GetPaymentStatusOutcome.NO_PAYMENT) {
            return List.of();
        }
        return release(
                input.getOrderId(),
                StockReleaseReason.RESERVATION_EXPIRED,
                expired,
                StockReservationTransitions::ensureCanExpireReservation);
    }

    @Override
    public ConfirmStockReservationResult confirmStockReservation(ConfirmStockReservationInput input) {

        log.debug("Request confirmStockReservation: {}", input);

        // lines locked: a release racing this one commits first and is seen here (NOT_HELD), or waits for it
        var reservations = stockReservationRepository.findByOrderIdForUpdate(input.getOrderId());
        if (reservations.isEmpty()) {
            throw new java.util.NoSuchElementException("StockReservation not found for order " + input.getOrderId());
        }
        // NOT_HELD: some line is no longer RESERVED (released by the timer); checked before any change
        if (reservations.stream().anyMatch(r -> r.getStatus() != ReservationStatus.RESERVED)) {
            return new ConfirmStockReservationResult()
                    .setOutcome(ConfirmStockReservationOutcome.NOT_HELD)
                    .setNotHeld(new StockReservationNotHeldResult().setOrderId(input.getOrderId()));
        }
        reservations.forEach(StockReservationTransitions::ensureCanConfirmStockReservation);

        var confirmedAt = clock.instant();
        // move reserved to sold, one position per sku, locked in sku order (stable lock order)
        var quantities = new TreeMap<String, Integer>();
        reservations.forEach(r -> quantities.merge(r.getSku(), r.getQuantity(), Integer::sum));
        for (var entry : quantities.entrySet()) {
            var position = inventoryPositionRepository
                    .findBySku(entry.getKey())
                    .orElseThrow(() -> new java.util.NoSuchElementException(
                            "InventoryPosition not found for sku " + entry.getKey()));
            position.setReservedQuantity(position.getReservedQuantity() - entry.getValue());
            position.setSoldQuantity(position.getSoldQuantity() + entry.getValue());
            inventoryPositionRepository.save(position);
        }
        for (var reservation : reservations) {
            reservation.setStatus(ReservationStatus.CONFIRMED).setConfirmedAt(confirmedAt);
        }
        var saved = stockReservationRepository.saveAll(reservations);

        // emit events
        var event = new StockReservationConfirmed().setOrderId(input.getOrderId()).setConfirmedAt(confirmedAt);
        saved.forEach(r -> event.addItems(new StockReservationConfirmedItem()
                .setReservationId(r.getReservationId())
                .setSku(r.getSku())
                .setQuantity(r.getQuantity())));
        eventPublisher.onStockReservationConfirmed(event);
        return new ConfirmStockReservationResult()
                .setOutcome(ConfirmStockReservationOutcome.CONFIRMED)
                .setConfirmed(new StockReservationConfirmedResult()
                        .setOrderId(input.getOrderId())
                        .setConfirmedAt(confirmedAt));
    }
}
