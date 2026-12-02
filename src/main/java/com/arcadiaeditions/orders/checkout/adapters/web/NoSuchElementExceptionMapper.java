package com.arcadiaeditions.orders.checkout.adapters.web;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.NoSuchElementException;

/** A missing aggregate (NoSuchElementException) is a 404 problem detail. */
@Provider
@ApplicationScoped
public class NoSuchElementExceptionMapper implements ExceptionMapper<NoSuchElementException> {

    @Override
    public Response toResponse(NoSuchElementException exception) {
        return ProblemDetail.response(Response.Status.NOT_FOUND, exception.getMessage());
    }
}
