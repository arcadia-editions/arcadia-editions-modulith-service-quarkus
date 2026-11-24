package com.arcadiaeditions.notifications.consumer.events.processing.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.notifications.consumer.domain.events.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface PaymentsProcessingEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.notifications.consumer.service.dtos.SendOrderConfirmationInput asSendOrderConfirmationInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured event);
}
