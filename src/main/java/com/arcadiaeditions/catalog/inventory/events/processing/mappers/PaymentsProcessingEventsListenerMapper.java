package com.arcadiaeditions.catalog.inventory.events.processing.mappers;

import com.arcadiaeditions.catalog.inventory.domain.events.*;
import com.arcadiaeditions.common.mappers.BaseMapper;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface PaymentsProcessingEventsListenerMapper {

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentDeclined event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentRetryExhausted event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentVoided event);

    /** Add `@Mapping` here when MapStruct cannot infer the conversion. */
    com.arcadiaeditions.catalog.inventory.service.dtos.ReleaseStockInput asReleaseStockInput(
            com.arcadiaeditions.payments.processing.domain.event.PaymentVoidFailed event);
}
