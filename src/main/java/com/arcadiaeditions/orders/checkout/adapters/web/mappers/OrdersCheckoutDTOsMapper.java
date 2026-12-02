package com.arcadiaeditions.orders.checkout.adapters.web.mappers;

import com.arcadiaeditions.common.mappers.BaseMapper;
import com.arcadiaeditions.orders.checkout.adapters.web.dtos.*;
import com.arcadiaeditions.orders.checkout.core.domain.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import java.math.*;
import java.time.*;
import java.util.*;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;

@Mapper(
        componentModel = "cdi",
        uses = BaseMapper.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface OrdersCheckoutDTOsMapper {

    // request mappings
    StartOrderCheckoutInput asStartOrderCheckoutInput(StartOrderCheckoutInputDTO dto);

    // response mappings

    OrderDTO asOrderDTO(Order entity);
}
