package com.arcadiaeditions.notifications.consumer.events.checkout.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.notifications.consumer.domain.events.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface OrdersCheckoutEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.notifications.consumer.service.dtos.SendStockUnavailableNotificationInput
            asSendStockUnavailableNotificationInput(
                    com.arcadiaeditions.orders.checkout.core.domain.events.StockUnavailable event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.notifications.consumer.service.dtos.SendOrderCancelledNotificationInput
            asSendOrderCancelledNotificationInput(
                    com.arcadiaeditions.orders.checkout.core.domain.events.OrderCancelled event);
}
