package com.arcadiaeditions.catalog.inventory.service.impl;

import com.arcadiaeditions.catalog.inventory.domain.*;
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

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public InventoryServiceImpl(
            StockReservationRepository stockReservationRepository,
            InventoryPositionRepository inventoryPositionRepository,
            Clock clock,
            com.arcadiaeditions.common.FlowProperties flowProperties,
            InventoryServiceMapper inventoryServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.stockReservationRepository = stockReservationRepository;
        this.inventoryPositionRepository = inventoryPositionRepository;
        this.clock = clock;
        this.flowProperties = flowProperties;

        this.inventoryServiceMapper = inventoryServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public ReserveStockResult reserveStock(ReserveStockInput input) {

        log.debug("Request reserveStock: {}", input);

        // sum repeated skus, lock one position per sku in sku order (stable lock order)
        var requested = new TreeMap<String, Integer>();
        input.getItems().forEach(item -> requested.merge(item.getSku(), item.getQuantity(), Integer::sum));
        var positions = new HashMap<String, InventoryPosition>();
        for (var entry : requested.entrySet()) {
            var position = inventoryPositionRepository.findBySku(entry.getKey());
            if (position.isEmpty() || position.get().getAvailableQuantity() < entry.getValue()) {
                // TODO T-17: unavailable branch (StockUnavailableResult)
                throw new IllegalStateException("Stock unavailable for sku " + entry.getKey());
            }
            positions.put(entry.getKey(), position.get());
        }

        var reservedAt = clock.instant();
        var expiresAt = reservedAt.plus(flowProperties.reservation().window());
        var reservations = input.getItems().stream()
                .map(item -> new StockReservation()
                        .setReservationId("RES-" + UUID.randomUUID())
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

        // TODO CUSTOM_REQUIRED: load the StockReservation(s) this transition applies to, e.g. by a correlation key in
        // the input
        java.util.List<StockReservation> stockReservations = java.util.List.of();
        for (var existingStockReservation : stockReservations) {
            StockReservationTransitions.ensureCanReleaseStock(existingStockReservation);
            inventoryServiceMapper.update(existingStockReservation, input);
            existingStockReservation.setStatus(ReservationStatus.RELEASED);
        }
        stockReservations = stockReservationRepository.saveAll(stockReservations);
        // emit events
        for (var eventSource : stockReservations) {
            eventPublisher.onStockReleased(eventsMapper.asStockReleased(eventSource));
        }
        return stockReservations;
    }

    @Override
    public List<StockReservation> expireReservation(ExpireReservationInput input) {
        // TODO: call PaymentsProcessingZdl PaymentsProcessingService.getPaymentStatus(GetPaymentStatusInput) ->
        // GetPaymentStatusResult

        log.debug("Request expireReservation: {}", input);

        // TODO CUSTOM_REQUIRED: load the StockReservation(s) this transition applies to, e.g. by a correlation key in
        // the input
        java.util.List<StockReservation> stockReservations = java.util.List.of();
        for (var existingStockReservation : stockReservations) {
            StockReservationTransitions.ensureCanExpireReservation(existingStockReservation);
            inventoryServiceMapper.update(existingStockReservation, input);
            existingStockReservation.setStatus(ReservationStatus.RELEASED);
        }
        stockReservations = stockReservationRepository.saveAll(stockReservations);
        // emit events
        for (var eventSource : stockReservations) {
            eventPublisher.onStockReleased(eventsMapper.asStockReleased(eventSource));
        }
        return stockReservations;
    }

    @Override
    public ConfirmStockReservationResult confirmStockReservation(ConfirmStockReservationInput input) {

        log.debug("Request confirmStockReservation: {}", input);

        // TODO CUSTOM_REQUIRED: load the StockReservation this transition applies to, e.g. by a correlation key in the
        // input
        StockReservation foundStockReservation = java.util.List.<StockReservation>of().stream()
                .findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("StockReservation not found"));
        StockReservationTransitions.ensureCanConfirmStockReservation(foundStockReservation);
        inventoryServiceMapper.update(foundStockReservation, input);
        foundStockReservation.setStatus(ReservationStatus.CONFIRMED);
        var saved = stockReservationRepository.save(foundStockReservation);
        // emit events
        eventPublisher.onStockReservationConfirmed(eventsMapper.asStockReservationConfirmed(input));
        return inventoryServiceMapper.asConfirmStockReservationResult(saved);
    }
}
