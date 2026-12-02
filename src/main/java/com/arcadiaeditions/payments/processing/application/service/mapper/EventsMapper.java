package com.arcadiaeditions.payments.processing.application.service.mapper;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.*;
import com.arcadiaeditions.payments.processing.domain.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface EventsMapper {
    @Mapping(target = "reason", source = "failureReason")
    com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined asPaymentDeclined(Payment payment);

    com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted asPaymentRetryExhausted(Payment payment);

    com.arcadiaeditions.payments.processing.domain.event.PaymentCaptured asPaymentCaptured(Payment payment);

    com.arcadiaeditions.payments.processing.domain.event.PaymentAuthorized asPaymentAuthorized(Payment payment);

    com.arcadiaeditions.payments.processing.domain.event.PaymentRetried asPaymentRetried(Payment payment);

    @Mapping(target = "reason", source = "failureReason")
    @Mapping(target = "failedAt", ignore = true) // set by capturePayment: the capture failure time
    com.arcadiaeditions.payments.processing.domain.event.PaymentCaptureFailed asPaymentCaptureFailed(Payment payment);

    com.arcadiaeditions.payments.processing.domain.event.PaymentVoided asPaymentVoided(Payment payment);

    @Mapping(target = "reason", source = "failureReason")
    @Mapping(target = "failedAt", source = "voidFailedAt")
    com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed asPaymentVoidFailed(Payment payment);

    @Mapping(target = "reason", source = "failureReason")
    com.arcadiaeditions.payments.processing.domain.event.PaymentFailed asPaymentFailed(Payment payment);
}
