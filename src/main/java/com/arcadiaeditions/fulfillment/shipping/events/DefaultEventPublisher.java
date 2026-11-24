package com.arcadiaeditions.fulfillment.shipping.events;

import com.arcadiaeditions.fulfillment.shipping.EventPublisher;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

@ApplicationScoped
public class DefaultEventPublisher implements EventPublisher {

    private final Event<FulfillmentScheduled> fulfillmentScheduled;

    private final Event<FulfillmentReadyToShip> fulfillmentReadyToShip;

    private final Event<FulfillmentFailed> fulfillmentFailed;

    private final Event<FulfillmentCancelled> fulfillmentCancelled;

    @Inject
    public DefaultEventPublisher(
            Event<FulfillmentScheduled> fulfillmentScheduled,
            Event<FulfillmentReadyToShip> fulfillmentReadyToShip,
            Event<FulfillmentFailed> fulfillmentFailed,
            Event<FulfillmentCancelled> fulfillmentCancelled) {

        this.fulfillmentScheduled = fulfillmentScheduled;

        this.fulfillmentReadyToShip = fulfillmentReadyToShip;

        this.fulfillmentFailed = fulfillmentFailed;

        this.fulfillmentCancelled = fulfillmentCancelled;
    }

    @Override
    public void onFulfillmentScheduled(FulfillmentScheduled event) {
        fulfillmentScheduled.fire(event);
    }

    @Override
    public void onFulfillmentReadyToShip(FulfillmentReadyToShip event) {
        fulfillmentReadyToShip.fire(event);
    }

    @Override
    public void onFulfillmentFailed(FulfillmentFailed event) {
        fulfillmentFailed.fire(event);
    }

    @Override
    public void onFulfillmentCancelled(FulfillmentCancelled event) {
        fulfillmentCancelled.fire(event);
    }
}
