package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.fulfillment.shipping.domain.*;
import com.arcadiaeditions.fulfillment.shipping.domain.events.*;
import com.arcadiaeditions.fulfillment.shipping.dtos.*;
import com.arcadiaeditions.fulfillment.shipping.mappers.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service implementation for managing [Fulfillment].
 */
@ApplicationScoped
@Transactional
public class FulfillmentShippingServiceImpl implements FulfillmentShippingService {

    private final FulfillmentRepository fulfillmentRepository;

    private final FulfillmentShippingServiceMapper fulfillmentShippingServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public FulfillmentShippingServiceImpl(
            FulfillmentRepository fulfillmentRepository,
            FulfillmentShippingServiceMapper fulfillmentShippingServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.fulfillmentRepository = fulfillmentRepository;

        this.fulfillmentShippingServiceMapper = fulfillmentShippingServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public Fulfillment scheduleFulfillment(ScheduleFulfillmentInput input) {

        log.debug("Request scheduleFulfillment: {}", input);

        var fulfillment = fulfillmentShippingServiceMapper.update(new Fulfillment(), input);
        // TODO: implement this method
        // emit events
        eventPublisher.onFulfillmentScheduled(eventsMapper.asFulfillmentScheduled(fulfillment));
        eventPublisher.onFulfillmentFailed(eventsMapper.asFulfillmentFailed(fulfillment));
        return fulfillment;
    }

    @Override
    public Fulfillment recordPaymentCaptured(RecordPaymentCapturedInput input) {

        log.debug("Request recordPaymentCaptured: {}", input);

        var fulfillment = fulfillmentShippingServiceMapper.update(new Fulfillment(), input);
        // TODO: implement this method
        return fulfillment;
    }

    @Override
    public Fulfillment markReadyToShip(Long id) {

        log.debug("Request markReadyToShip: {}", id);

        var existingFulfillment = fulfillmentRepository.findById(id);
        if (existingFulfillment == null) {
            throw new java.util.NoSuchElementException("Fulfillment not found with id: " + id);
        }
        FulfillmentTransitions.ensureCanMarkReadyToShip(existingFulfillment);
        existingFulfillment.setStatus(FulfillmentStatus.READY_TO_SHIP);
        var fulfillment = fulfillmentRepository.save(existingFulfillment);
        // emit events
        eventPublisher.onFulfillmentReadyToShip(eventsMapper.asFulfillmentReadyToShip(fulfillment));
        return fulfillment;
    }

    @Override
    public Fulfillment cancelFulfillment(CancelFulfillmentInput input) {

        log.debug("Request cancelFulfillment: {}", input);

        // TODO CUSTOM_REQUIRED: load the Fulfillment this transition applies to, e.g. by a correlation key in the input
        Fulfillment foundFulfillment =
                java.util.List.<Fulfillment>of().stream().findFirst().orElse(null);
        if (foundFulfillment == null) {
            return null;
        }
        FulfillmentTransitions.ensureCanCancelFulfillment(foundFulfillment);
        fulfillmentShippingServiceMapper.update(foundFulfillment, input);
        foundFulfillment.setStatus(FulfillmentStatus.CANCELLED);
        var saved = fulfillmentRepository.save(foundFulfillment);
        // emit events
        eventPublisher.onFulfillmentCancelled(eventsMapper.asFulfillmentCancelled(saved));
        return saved;
    }
}
