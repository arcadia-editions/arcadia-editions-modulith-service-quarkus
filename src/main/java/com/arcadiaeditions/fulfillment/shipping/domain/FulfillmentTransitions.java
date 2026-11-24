package com.arcadiaeditions.fulfillment.shipping.domain;

import java.util.Arrays;
import java.util.List;

public final class FulfillmentTransitions {

    private FulfillmentTransitions() {}

    public static void ensureCanMarkReadyToShip(Fulfillment entity) {
        require("markReadyToShip", entity, FulfillmentStatus.SCHEDULED);
    }

    public static void ensureCanCancelFulfillment(Fulfillment entity) {
        require("cancelFulfillment", entity, FulfillmentStatus.SCHEDULED, FulfillmentStatus.READY_TO_SHIP);
    }

    private static void require(String command, Fulfillment entity, FulfillmentStatus... allowed) {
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
