package com.arcadiaeditions.payments.processing.adapter.driving.event.processing.mapper;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.payments.processing.domain.event.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface PaymentsProcessingServiceEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.ReauthorizePaymentInput
            asReauthorizePaymentInput(PaymentRetried event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.RetryPaymentInput asRetryPaymentInput(
            PaymentFailed event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.payments.processing.application.port.driving.dto.VoidPaymentInput asVoidPaymentInput(
            PaymentCaptureFailed event);
}
