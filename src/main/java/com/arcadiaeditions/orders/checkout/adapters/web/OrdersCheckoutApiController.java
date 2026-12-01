package com.arcadiaeditions.orders.checkout.adapters.web;

import com.arcadiaeditions.orders.checkout.adapters.web.dtos.*;
import com.arcadiaeditions.orders.checkout.adapters.web.mappers.*;
import com.arcadiaeditions.orders.checkout.core.inbound.*;
import com.arcadiaeditions.orders.checkout.core.inbound.dtos.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JAX-RS resource for OrdersCheckout.
 */
@ApplicationScoped
@Path("/")
public class OrdersCheckoutApiController {

    private final OrdersCheckoutService ordersCheckoutService;

    private final OrdersCheckoutDTOsMapper mapper;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public OrdersCheckoutApiController(OrdersCheckoutService ordersCheckoutService, OrdersCheckoutDTOsMapper mapper) {

        this.ordersCheckoutService = ordersCheckoutService;

        this.mapper = mapper;
    }

    @POST
    @Path("/orders/start-checkout")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response startOrderCheckout(@Valid StartOrderCheckoutInputDTO reqBody) {
        log.debug("REST request to startOrderCheckout: {}", reqBody);
        var input = mapper.asStartOrderCheckoutInput(reqBody);
        var order = ordersCheckoutService.startOrderCheckout(input);
        var responseDTO = mapper.asOrderDTO(order);
        return Response.status(201).entity(responseDTO).build();
    }

    @GET
    @Path("/orders/{id: [0-9]+}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getOrder(@PathParam("id") Long id) {
        log.debug("REST request to getOrder: {}", id);
        var order = ordersCheckoutService.getOrder(id);
        if (order != null) {
            return Response.status(200).entity(mapper.asOrderDTO(order)).build();
        }
        return Response.status(404).build();
    }

    /** A non-numeric id: Quarkus REST would answer 404 for an unconvertible Long, the contract says 400. */
    @GET
    @Path("/orders/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getOrderInvalidId(@PathParam("id") String id) {
        log.debug("REST request to getOrder with an invalid id: {}", id);
        return ProblemDetail.response(Response.Status.BAD_REQUEST, "Invalid order id: " + id);
    }
}
