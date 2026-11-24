package com.arcadiaeditions.orders.checkout.adapters.events.inventory.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface CatalogInventoryEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.orders.checkout.core.inbound.dtos.CancelOrderInput asCancelOrderInput(
            com.arcadiaeditions.catalog.inventory.domain.events.StockReleased event);
}
