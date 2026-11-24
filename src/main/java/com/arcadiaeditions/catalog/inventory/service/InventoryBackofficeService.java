package com.arcadiaeditions.catalog.inventory.service;

import com.arcadiaeditions.catalog.inventory.domain.*;
import com.arcadiaeditions.catalog.inventory.service.dtos.*;
import java.math.*;
import java.time.*;
import java.util.*;

/**
 * Inbound service port for managing [InventoryPosition].
 */
@org.jmolecules.architecture.layered.ApplicationLayer
public interface InventoryBackofficeService {

    /**
     *
     *
     */
    public InventoryPosition createInventoryPosition(CreateInventoryPositionInput input);

    /**
     *
     *
     * With Events: [StockReceived].
     *
     */
    public InventoryPosition receiveStock(ReceiveStockInput input);

    /**
     *
     *
     * With Events: [StockAdjusted].
     *
     */
    public InventoryPosition adjustStock(AdjustStockInput input);
}
