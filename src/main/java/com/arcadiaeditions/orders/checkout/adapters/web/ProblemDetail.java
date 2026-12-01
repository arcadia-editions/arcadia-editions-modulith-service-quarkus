package com.arcadiaeditions.orders.checkout.adapters.web;

import jakarta.ws.rs.core.Response;

/** RFC 7807 problem detail (type about:blank, title = HTTP reason phrase). */
public class ProblemDetail {

    static final String MEDIA_TYPE = "application/problem+json";

    private final String type;
    private final String title;
    private final int status;
    private final String detail;

    public ProblemDetail(String type, String title, int status, String detail) {
        this.type = type;
        this.title = title;
        this.status = status;
        this.detail = detail;
    }

    static Response response(Response.Status status, String detail) {
        var body = new ProblemDetail("about:blank", status.getReasonPhrase(), status.getStatusCode(), detail);
        return Response.status(status).type(MEDIA_TYPE).entity(body).build();
    }

    public String getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public int getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }
}
