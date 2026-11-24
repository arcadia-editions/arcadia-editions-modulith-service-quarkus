package com.arcadiaeditions.catalog.inventory.config;

import com.arcadiaeditions.catalog.inventory.repository.jpa.*;
import com.arcadiaeditions.catalog.inventory.repository.jpa.inmemory.*;

public class RepositoriesInMemoryConfig {

    protected final StockReservationRepositoryInMemory stockReservationRepository =
            new StockReservationRepositoryInMemory();

    public StockReservationRepositoryInMemory stockReservationRepository() {
        return stockReservationRepository;
    }

    protected final InventoryPositionRepositoryInMemory inventoryPositionRepository =
            new InventoryPositionRepositoryInMemory();

    public InventoryPositionRepositoryInMemory inventoryPositionRepository() {
        return inventoryPositionRepository;
    }
}
