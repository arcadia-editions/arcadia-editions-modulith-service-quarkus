package com.arcadiaeditions.fulfillment.shipping;

import com.arcadiaeditions.common.BusinessIds;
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

    private final FulfillmentDecision fulfillmentDecision;
    private final Clock clock;

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public FulfillmentShippingServiceImpl(
            FulfillmentRepository fulfillmentRepository,
            FulfillmentShippingServiceMapper fulfillmentShippingServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper,
            FulfillmentDecision fulfillmentDecision,
            Clock clock) {

        this.fulfillmentRepository = fulfillmentRepository;

        this.fulfillmentShippingServiceMapper = fulfillmentShippingServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
        this.fulfillmentDecision = fulfillmentDecision;
        this.clock = clock;
    }

    @Override
    public Fulfillment scheduleFulfillment(ScheduleFulfillmentInput input) {

        log.debug("Request scheduleFulfillment: {}", input);

        // one Fulfillment per order: OrderConfirmed redelivered changes nothing and emits nothing
        var existing = fulfillmentRepository.findByOrderId(input.getOrderId());
        if (existing.isPresent()) {
            log.debug(
                    "scheduleFulfillment: fulfillment of order {} already {}",
                    input.getOrderId(),
                    existing.get().getStatus());
            return existing.get();
        }

        var fulfillment = fulfillmentShippingServiceMapper.update(new Fulfillment(), input);
        fulfillment.setFulfillmentId(BusinessIds.fulfillment());

        var shippingAddress = input.getShippingAddress();
        var result = fulfillmentDecision.decide(new FulfillmentDecision.DecisionRequest(
                input.getOrderId(),
                shippingAddress != null ? shippingAddress.getPostalCode() : null,
                shippingAddress != null ? shippingAddress.getCountry() : null,
                input.getItems().stream()
                        .map(item -> new FulfillmentDecision.Item(item.getSku(), item.getQuantity()))
                        .toList()));

        if (!result.scheduled()) {
            fulfillment.setStatus(FulfillmentStatus.FAILED);
            fulfillment.setFailureReason(result.reason());
            fulfillment.setFailedAt(Instant.now(clock));
            fulfillment = fulfillmentRepository.save(fulfillment);
            eventPublisher.onFulfillmentFailed(eventsMapper.asFulfillmentFailed(fulfillment));
            return fulfillment;
        }

        fulfillment.setStatus(FulfillmentStatus.SCHEDULED);
        fulfillment.setScheduledAt(Instant.now(clock));
        fulfillment = fulfillmentRepository.save(fulfillment);
        eventPublisher.onFulfillmentScheduled(eventsMapper.asFulfillmentScheduled(fulfillment));
        return fulfillment;
    }

    @Override
    public Fulfillment recordPaymentCaptured(RecordPaymentCapturedInput input) {

        log.debug("Request recordPaymentCaptured: {}", input);

        var found = fulfillmentRepository.findByOrderId(input.getOrderId());
        if (found.isEmpty()) {
            log.debug("recordPaymentCaptured: no fulfillment for order {}", input.getOrderId());
            return null;
        }
        var fulfillment = found.get();
        // no-op when not SCHEDULED or already recorded (redelivery); no state change, no event
        if (fulfillment.getStatus() != FulfillmentStatus.SCHEDULED || fulfillment.getPaymentCapturedAt() != null) {
            return fulfillment;
        }
        fulfillment.setPaymentCapturedAt(input.getCapturedAt());
        return fulfillmentRepository.save(fulfillment);
    }

    @Override
    public Fulfillment markReadyToShip(Long id) {

        log.debug("Request markReadyToShip: {}", id);

        var existingFulfillment = fulfillmentRepository.findById(id);
        if (existingFulfillment == null) {
            throw new java.util.NoSuchElementException("Fulfillment not found with id: " + id);
        }
        FulfillmentTransitions.ensureCanMarkReadyToShip(existingFulfillment);
        // the warehouse ships only after capture: refused, no transition, no event
        if (existingFulfillment.getPaymentCapturedAt() == null) {
            throw new PaymentNotCapturedException(existingFulfillment.getFulfillmentId());
        }
        existingFulfillment.setStatus(FulfillmentStatus.READY_TO_SHIP);
        existingFulfillment.setReadyAt(Instant.now(clock));
        var fulfillment = fulfillmentRepository.save(existingFulfillment);
        // emit events
        eventPublisher.onFulfillmentReadyToShip(eventsMapper.asFulfillmentReadyToShip(fulfillment));
        return fulfillment;
    }

    @Override
    public Fulfillment cancelFulfillment(CancelFulfillmentInput input) {

        log.debug("Request cancelFulfillment: {}", input);

        var found = fulfillmentRepository.findByOrderId(input.getOrderId());
        if (found.isEmpty()) {
            log.debug("cancelFulfillment: no fulfillment for order {}", input.getOrderId());
            return null;
        }
        var foundFulfillment = found.get();
        // no-op, no event, when FAILED or CANCELLED (redelivery)
        if (foundFulfillment.getStatus() != FulfillmentStatus.SCHEDULED
                && foundFulfillment.getStatus() != FulfillmentStatus.READY_TO_SHIP) {
            return foundFulfillment;
        }
        FulfillmentTransitions.ensureCanCancelFulfillment(foundFulfillment);
        foundFulfillment.setStatus(FulfillmentStatus.CANCELLED);
        foundFulfillment.setCancellationReason(input.getReason());
        foundFulfillment.setCancelledAt(Instant.now(clock));
        var saved = fulfillmentRepository.save(foundFulfillment);
        // emit events
        eventPublisher.onFulfillmentCancelled(eventsMapper.asFulfillmentCancelled(saved));
        return saved;
    }
}
