package com.arcadiaeditions.orders.checkout.adapters.web;

import com.arcadiaeditions.orders.checkout.adapters.web.dtos.StockUnavailableDTO;
import com.arcadiaeditions.orders.checkout.adapters.web.dtos.StockUnavailableItemDTO;
import com.arcadiaeditions.orders.checkout.core.inbound.StockUnavailableException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** StockUnavailable on startOrderCheckout is a 409 with the StockUnavailable body of the OpenAPI. */
@Provider
@ApplicationScoped
public class StockUnavailableExceptionMapper implements ExceptionMapper<StockUnavailableException> {

    @Override
    public Response toResponse(StockUnavailableException exception) {
        var event = exception.getEvent();
        var body = new StockUnavailableDTO().orderId(event.getOrderId());
        event.getUnavailableItems()
                .forEach(item -> body.addUnavailableItemsItem(new StockUnavailableItemDTO()
                        .sku(item.getSku())
                        .requestedQuantity(item.getRequestedQuantity())
                        .availableQuantity(item.getAvailableQuantity())));
        return Response.status(Response.Status.CONFLICT)
                .type(MediaType.APPLICATION_JSON)
                .entity(body)
                .build();
    }
}
