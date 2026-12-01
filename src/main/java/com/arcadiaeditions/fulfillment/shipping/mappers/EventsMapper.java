package com.arcadiaeditions.fulfillment.shipping.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.fulfillment.shipping.domain.*;
import com.arcadiaeditions.fulfillment.shipping.dtos.*;
import org.mapstruct.Mapper;

@Mapper(componentModel = "cdi", uses = BaseMapper.class)
public interface EventsMapper {
    com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentScheduled asFulfillmentScheduled(
            Fulfillment fulfillment);

    @org.mapstruct.Mapping(target = "reason", source = "failureReason")
    com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentFailed asFulfillmentFailed(
            Fulfillment fulfillment);

    @org.mapstruct.Mapping(target = "reason", source = "cancellationReason")
    com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentCancelled asFulfillmentCancelled(
            Fulfillment fulfillment);

    com.arcadiaeditions.fulfillment.shipping.domain.events.FulfillmentReadyToShip asFulfillmentReadyToShip(
            Fulfillment fulfillment);
}
