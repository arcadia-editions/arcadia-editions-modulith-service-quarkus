package com.arcadiaeditions.catalog.products.domain;

import java.util.Arrays;
import java.util.List;

public final class ProductTransitions {

    private ProductTransitions() {}

    public static void ensureCanUpdateProduct(Product entity) {
        require("updateProduct", entity, ProductStatus.DRAFT, ProductStatus.PUBLISHED);
    }

    public static void ensureCanPublishProduct(Product entity) {
        require("publishProduct", entity, ProductStatus.DRAFT);
    }

    public static void ensureCanRetireProduct(Product entity) {
        require("retireProduct", entity, ProductStatus.DRAFT, ProductStatus.PUBLISHED);
    }

    private static void require(String command, Product entity, ProductStatus... allowed) {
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
