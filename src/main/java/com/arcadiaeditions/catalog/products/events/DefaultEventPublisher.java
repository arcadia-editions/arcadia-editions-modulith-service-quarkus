package com.arcadiaeditions.catalog.products.events;

import com.arcadiaeditions.catalog.products.EventPublisher;
import com.arcadiaeditions.catalog.products.domain.events.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;

@ApplicationScoped
public class DefaultEventPublisher implements EventPublisher {

    private final Event<ProductPublished> productPublished;

    private final Event<ProductRetired> productRetired;

    @Inject
    public DefaultEventPublisher(Event<ProductPublished> productPublished, Event<ProductRetired> productRetired) {

        this.productPublished = productPublished;

        this.productRetired = productRetired;
    }

    @Override
    public void onProductPublished(ProductPublished event) {
        productPublished.fire(event);
    }

    @Override
    public void onProductRetired(ProductRetired event) {
        productRetired.fire(event);
    }
}
