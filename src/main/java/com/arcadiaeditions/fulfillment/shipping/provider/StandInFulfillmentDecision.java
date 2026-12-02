package com.arcadiaeditions.fulfillment.shipping.provider;

import com.arcadiaeditions.fulfillment.shipping.FulfillmentDecision;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Deterministic stand-in for the warehouse/carrier decision (data.sql header assumptions): shipping postal code
 * 00000 fails with carrier_unavailable; any other value is scheduled.
 */
@ApplicationScoped
@org.jmolecules.architecture.hexagonal.SecondaryAdapter
public class StandInFulfillmentDecision implements FulfillmentDecision {

    public static final String POSTAL_CARRIER_UNAVAILABLE = "00000";

    @Override
    public DecisionResult decide(DecisionRequest request) {
        if (POSTAL_CARRIER_UNAVAILABLE.equals(request.postalCode())) {
            return DecisionResult.failed(CARRIER_UNAVAILABLE);
        }
        return DecisionResult.scheduledResult();
    }
}
