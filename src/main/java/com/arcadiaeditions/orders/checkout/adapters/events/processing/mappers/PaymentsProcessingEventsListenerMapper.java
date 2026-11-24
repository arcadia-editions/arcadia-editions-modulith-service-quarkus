package com.arcadiaeditions.orders.checkout.adapters.events.processing.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.orders.checkout.core.domain.events.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface PaymentsProcessingEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.orders.checkout.core.inbound.dtos.ConfirmOrderInput asConfirmOrderInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized event);
}
