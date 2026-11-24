package com.arcadiaeditions.payments.processing.adapter.driving.event.shipping.mapper;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.payments.processing.domain.event.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface FulfillmentShippingEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.CapturePaymentInput asCapturePaymentInput(
            com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentScheduled event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.VoidPaymentInput asVoidPaymentInput(
            com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentFailed event);
}
