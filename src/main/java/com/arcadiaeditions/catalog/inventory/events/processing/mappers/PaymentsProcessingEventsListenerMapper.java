package com.arcadiaeditions.catalog.inventory.events.processing.mappers;

import com.arcadiaeditions.catalog.inventory.domain.events.*;
import com.arcadiaeditions.common.mappers.BaseMapper;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface PaymentsProcessingEventsListenerMapper {

    /** Release reason is the event type, not the gateway's free-text reason. */
    @Mapping(target = "reason", constant = "PAYMENT_DECLINED")
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined event);

    /** Release reason is the event type, not the gateway's free-text reason. */
    @Mapping(target = "reason", constant = "PAYMENT_RETRY_EXHAUSTED")
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted event);

    /** Release reason is the event type, not the void's free-text reason. */
    @Mapping(target = "reason", constant = "PAYMENT_VOIDED")
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentVoided event);

    /** Release reason is the event type, not the void failure's free-text reason. */
    @Mapping(target = "reason", constant = "PAYMENT_VOID_FAILED")
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed event);
}
