package com.arcadiaeditions.fulfillment.shipping.checkout.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface OrdersCheckoutEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.fulfillment.shipping.dtos.ScheduleFulfillmentInput asScheduleFulfillmentInput(
            com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmed event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.fulfillment.shipping.dtos.CancelFulfillmentInput asCancelFulfillmentInput(
            com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled event);
}
