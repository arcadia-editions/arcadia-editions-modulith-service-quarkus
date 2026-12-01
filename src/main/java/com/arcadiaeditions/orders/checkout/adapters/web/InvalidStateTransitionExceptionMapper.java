package com.arcadiaeditions.orders.checkout.adapters.web;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Invalid state transition is a 409 problem detail. Each aggregate declares its own nested
 * InvalidStateTransitionException, so the match is the simple class name.
 * Any other IllegalStateException is a 500 problem detail and is logged.
 */
@Provider
@ApplicationScoped
public class InvalidStateTransitionExceptionMapper implements ExceptionMapper<IllegalStateException> {

    private static final Logger log = LoggerFactory.getLogger(InvalidStateTransitionExceptionMapper.class);

    @Override
    public Response toResponse(IllegalStateException exception) {
        if (!"InvalidStateTransitionException".equals(exception.getClass().getSimpleName())) {
            log.error("Internal Error", exception);
            return ProblemDetail.response(Response.Status.INTERNAL_SERVER_ERROR, "Internal error");
        }
        return ProblemDetail.response(Response.Status.CONFLICT, exception.getMessage());
    }
}
