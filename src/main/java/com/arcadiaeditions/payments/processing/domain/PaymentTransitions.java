package com.arcadiaeditions.payments.processing.domain;

import java.util.Arrays;
import java.util.List;

public final class PaymentTransitions {

    private PaymentTransitions() {}

    public static void ensureCanAuthorizePayment(Payment entity) {
        require("authorizePayment", entity, PaymentStatus.AUTHORIZATION_REQUESTED);
    }

    public static void ensureCanReauthorizePayment(Payment entity) {
        require("reauthorizePayment", entity, PaymentStatus.AUTHORIZATION_REQUESTED);
    }

    public static void ensureCanRetryPayment(Payment entity) {
        require("retryPayment", entity, PaymentStatus.FAILED);
    }

    public static void ensureCanCapturePayment(Payment entity) {
        require("capturePayment", entity, PaymentStatus.AUTHORIZED);
    }

    public static void ensureCanVoidPayment(Payment entity) {
        require("voidPayment", entity, PaymentStatus.AUTHORIZED, PaymentStatus.CAPTURE_FAILED);
    }

    private static void require(String command, Payment entity, PaymentStatus... allowed) {
        var current = entity.getStatus();
        if (current != null) {
            for (var candidate : allowed) {
                if (candidate == current) {
                    return;
                }
            }
        }
        throw new InvalidStateTransitionException(
                entity.getClass().getSimpleName(), entity.getId(), null, command, current, Arrays.asList(allowed));
    }

    public static class InvalidStateTransitionException extends IllegalStateException {
        private final String entityType;
        private final Object entityId;
        private final Object naturalId;
        private final String operation;
        private final Object currentState;
        private final List<?> allowedStates;

        public InvalidStateTransitionException(
                String entityType,
                Object entityId,
                Object naturalId,
                String operation,
                Object currentState,
                List<?> allowedStates) {
            super("Invalid state transition for " + entityType + " ("
                    + (naturalId != null ? naturalId : "id=" + entityId) + "): " + "operation '" + operation
                    + "' not allowed from state " + currentState + ", allowed states: " + allowedStates);
            this.entityType = entityType;
            this.entityId = entityId;
            this.naturalId = naturalId;
            this.operation = operation;
            this.currentState = currentState;
            this.allowedStates = allowedStates;
        }

        public String getEntityType() {
            return entityType;
        }

        public Object getEntityId() {
            return entityId;
        }

        public Object getNaturalId() {
            return naturalId;
        }

        public String getOperation() {
            return operation;
        }

        public Object getCurrentState() {
            return currentState;
        }

        public List<?> getAllowedStates() {
            return allowedStates;
        }
    }
}
