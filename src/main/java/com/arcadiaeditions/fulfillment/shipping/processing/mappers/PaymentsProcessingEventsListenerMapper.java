package com.arcadiaeditions.fulfillment.shipping.processing.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface PaymentsProcessingEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.fulfillment.shipping.dtos.RecordPaymentCapturedInput asRecordPaymentCapturedInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured event);
}
