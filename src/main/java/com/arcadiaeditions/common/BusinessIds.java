package com.arcadiaeditions.common;

import java.util.UUID;

/** Business ids: PREFIX-UUID. */
public final class BusinessIds {

    public static final String ORDER = "ORD-";
    public static final String PAYMENT = "PAY-";
    public static final String FULFILLMENT = "FUL-";
    public static final String NOTIFICATION = "NOT-";
    public static final String RESERVATION = "RES-";

    private BusinessIds() {}

    public static String order() {
        return next(ORDER);
    }

    public static String payment() {
        return next(PAYMENT);
    }

    public static String fulfillment() {
        return next(FULFILLMENT);
    }

    public static String notification() {
        return next(NOTIFICATION);
    }

    public static String reservation() {
        return next(RESERVATION);
    }

    private static String next(String prefix) {
        return prefix + UUID.randomUUID();
    }
}
