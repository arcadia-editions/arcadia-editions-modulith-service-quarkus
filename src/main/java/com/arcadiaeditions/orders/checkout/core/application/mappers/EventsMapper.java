package com.arcadiaeditions.orders.checkout.core.application.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface EventsMapper {
    @Mapping(target = "amount", source = "totalAmount")
    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCreated asOrderCreated(Order order);

    com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmed asOrderConfirmed(Order order);

    com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmationRejected asOrderConfirmationRejected(
            Order order);

    @Mapping(target = "reason", source = "cancellationReason")
    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled asOrderCancelled(Order order);

    com.arcadiaeditions.orders.checkout.core.domain.events.StockUnavailable asStockUnavailable(Order order);

    @Mapping(target = "orderId", source = "result.orderId")
    @Mapping(target = "customerId", source = "input.customerId")
    @Mapping(target = "customerEmail", source = "input.customerEmail")
    @Mapping(target = "unavailableItems", source = "result.unavailableItems")
    com.arcadiaeditions.orders.checkout.core.domain.events.StockUnavailable asStockUnavailable(
            StartOrderCheckoutInput input,
            com.arcadiaeditions.catalog.inventory.service.dtos.StockUnavailableResult result);
}
