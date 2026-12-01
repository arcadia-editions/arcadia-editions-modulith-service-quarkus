package com.arcadiaeditions.orders.checkout;

import com.arcadiaeditions.catalog.inventory.domain.StockReservation;
import com.arcadiaeditions.catalog.inventory.repository.jpa.StockReservationRepository;
import com.arcadiaeditions.catalog.inventory.service.InventoryService;
import com.arcadiaeditions.catalog.inventory.service.impl.InventoryServiceImpl;

/**
 * Fixture for {@code ModuleBoundariesTest#forbiddenCrossModuleDependenciesAreViolations}.
 * Not a bean. Names a repository, an impl and a domain class of catalog.inventory, plus the service interface.
 */
public class ForbiddenCrossModuleDependency {

    @SuppressWarnings("unused")
    private StockReservationRepository repository;

    @SuppressWarnings("unused")
    private InventoryServiceImpl serviceImpl;

    @SuppressWarnings("unused")
    private StockReservation domainType;

    @SuppressWarnings("unused")
    private InventoryService service;
}
