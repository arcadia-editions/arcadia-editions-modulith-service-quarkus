package com.arcadiaeditions.payments.processing.adapter.driving.event.checkout.mapper;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.payments.processing.domain.event.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface OrdersCheckoutEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.AuthorizePaymentInput asAuthorizePaymentInput(
            com.arcadiaeditions.orders.checkout.core.domain.events.OrderCreated event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.VoidPaymentInput asVoidPaymentInput(
            com.arcadiaeditions.orders.checkout.core.domain.events.OrderConfirmationRejected event);
}
