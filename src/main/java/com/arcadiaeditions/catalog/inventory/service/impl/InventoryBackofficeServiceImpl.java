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
 * Service implementation for managing [InventoryPosition].
 */
@ApplicationScoped
@Transactional
@org.jmolecules.architecture.layered.ApplicationLayer
public class InventoryBackofficeServiceImpl implements InventoryBackofficeService {

    private final InventoryPositionRepository inventoryPositionRepository;

    private final InventoryBackofficeServiceMapper inventoryBackofficeServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public InventoryBackofficeServiceImpl(
            InventoryPositionRepository inventoryPositionRepository,
            InventoryBackofficeServiceMapper inventoryBackofficeServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.inventoryPositionRepository = inventoryPositionRepository;

        this.inventoryBackofficeServiceMapper = inventoryBackofficeServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public InventoryPosition createInventoryPosition(CreateInventoryPositionInput input) {

        log.debug("[CRUD] Request to save InventoryPosition: {}", input);
        var inventoryPosition = inventoryBackofficeServiceMapper.update(new InventoryPosition(), input);
        inventoryPosition = inventoryPositionRepository.save(inventoryPosition);
        // TODO: may need to reload the entity to fetch relationships 'mapped by id'
        return inventoryPosition;
    }

    @Override
    public InventoryPosition receiveStock(ReceiveStockInput input) {

        log.debug("Request receiveStock: {}", input);

        var inventoryPosition = inventoryBackofficeServiceMapper.update(new InventoryPosition(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onStockReceived(eventsMapper.asStockReceived(inventoryPosition));
        return inventoryPosition;
    }

    @Override
    public InventoryPosition adjustStock(AdjustStockInput input) {

        log.debug("Request adjustStock: {}", input);

        var inventoryPosition = inventoryBackofficeServiceMapper.update(new InventoryPosition(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onStockAdjusted(eventsMapper.asStockAdjusted(inventoryPosition));
        return inventoryPosition;
    }
}
