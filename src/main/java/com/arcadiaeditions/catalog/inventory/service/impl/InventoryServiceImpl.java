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

    private final InventoryServiceMapper inventoryServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public InventoryServiceImpl(
            StockReservationRepository stockReservationRepository,
            InventoryServiceMapper inventoryServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.stockReservationRepository = stockReservationRepository;

        this.inventoryServiceMapper = inventoryServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public ReserveStockResult reserveStock(ReserveStockInput input) {

        log.debug("Request reserveStock: {}", input);

        var stockReservation = inventoryServiceMapper.update(new StockReservation(), input);
        // TODO: implement this method
        return inventoryServiceMapper.asReserveStockResult(stockReservation);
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
