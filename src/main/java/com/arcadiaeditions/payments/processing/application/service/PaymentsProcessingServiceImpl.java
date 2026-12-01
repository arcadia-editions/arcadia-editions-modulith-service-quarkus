package com.arcadiaeditions.payments.processing.application.service;

import com.arcadiaeditions.payments.processing.application.port.driven.event.*;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.*;
import com.arcadiaeditions.payments.processing.application.port.driven.provider.PaymentProvider;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.*;
import com.arcadiaeditions.payments.processing.application.service.mapper.*;
import com.arcadiaeditions.payments.processing.domain.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
import com.arcadiaeditions.common.FlowProperties;
import com.arcadiaeditions.common.Transactions;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service implementation for managing [Payment].
 */
@ApplicationScoped
@Transactional
@org.jmolecules.architecture.hexagonal.Application
public class PaymentsProcessingServiceImpl implements PaymentsProcessingService {

    private final PaymentRepository paymentRepository;

    private final PaymentsProcessingServiceMapper paymentsProcessingServiceMapper;

    private final EventPublisher eventPublisher;
    private final EventsMapper eventsMapper;

    private final PaymentProvider paymentProvider;

    private final Clock clock;

    private final FlowProperties flowProperties;

    /** Commits AUTHORIZATION_REQUESTED apart from the caller's transaction, before the processor call. */
    private final Transactions transactions;

    /** Runs each processor call, so the caller can stop waiting after the processor timeout. */
    private final ExecutorService processorCalls = Executors.newVirtualThreadPerTaskExecutor();

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public PaymentsProcessingServiceImpl(
            PaymentRepository paymentRepository,
            PaymentsProcessingServiceMapper paymentsProcessingServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper,
            PaymentProvider paymentProvider,
            Clock clock,
            FlowProperties flowProperties,
            Transactions transactions) {

        this.paymentRepository = paymentRepository;

        this.paymentsProcessingServiceMapper = paymentsProcessingServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
        this.paymentProvider = paymentProvider;
        this.clock = clock;
        this.flowProperties = flowProperties;
        this.transactions = transactions;
    }

    /** Stops the processor-call threads with the application. */
    @PreDestroy
    void shutdownProcessorCalls() {
        processorCalls.shutdownNow();
    }

    @Override
    public Payment authorizePayment(AuthorizePaymentInput input) {

        log.debug("Request authorizePayment: {}", input);

        // get-or-create by orderId (one Payment per order), committed AUTHORIZATION_REQUESTED in its own transaction
        // before the processor call, so a call in flight counts as started (getPaymentStatus)
        var created = new boolean[] {false};
        var payment = transactions.requiringNew(() -> {
            var existing = paymentRepository.findByOrderId(input.getOrderId());
            if (existing.isPresent()) {
                return existing.get();
            }
            var requested = paymentsProcessingServiceMapper.update(new Payment(), input);
            requested.setStatus(PaymentStatus.AUTHORIZATION_REQUESTED);
            requested.setAttemptCount(1);
            created[0] = true;
            return paymentRepository.save(requested);
        });
        if (!created[0]) {
            // creation only: redelivery of OrderCreated, a Payment exists in any state; nothing changes, no event
            log.debug("authorizePayment no-op, payment of order {} is {}", input.getOrderId(), payment.getStatus());
            return payment;
        }

        PaymentTransitions.ensureCanAuthorizePayment(payment);
        var request = new PaymentProvider.AuthorizationRequest(
                payment.getOrderId(),
                payment.getPaymentMethodId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getAttemptCount());
        var result = callProcessor(() -> paymentProvider.authorize(request));
        return saveOutcome(payment, result);
    }

    /** Saves the processor's answer in the caller's transaction: AUTHORIZED, DECLINED or FAILED, with its event. */
    private Payment saveOutcome(Payment payment, PaymentProvider.AuthorizationResult result) {
        switch (result.outcome()) {
            case AUTHORIZED -> {
                payment.setStatus(PaymentStatus.AUTHORIZED);
                payment.setProviderReference(result.providerReference());
                payment.setAuthorizedAt(Instant.now(clock));
                payment = paymentRepository.save(payment);
                eventPublisher.onPaymentAuthorized(eventsMapper.asPaymentAuthorized(payment));
            }
            case DECLINED -> {
                // no retry: the customer needs to act
                payment.setStatus(PaymentStatus.DECLINED);
                payment.setDeclinedAt(Instant.now(clock));
                payment.setFailureReason(result.reason());
                payment = paymentRepository.save(payment);
                eventPublisher.onPaymentDeclined(eventsMapper.asPaymentDeclined(payment));
            }
            case FAILED -> {
                // never left AUTHORIZATION_REQUESTED: timeout, a call that throws and a processor failure end FAILED
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailedAt(Instant.now(clock));
                payment.setFailureReason(result.reason());
                payment = paymentRepository.save(payment);
                eventPublisher.onPaymentFailed(eventsMapper.asPaymentFailed(payment));
            }
        }
        return payment;
    }

    /**
     * One processor call, abandoned after the processor timeout (ZFL header: 30 s): it then answers FAILED
     * processor_timeout; a call that throws answers FAILED processor_error.
     */
    private PaymentProvider.AuthorizationResult callProcessor(Callable<PaymentProvider.AuthorizationResult> call) {
        var timeout = flowProperties.payments().processor().timeout();
        var future = processorCalls.submit(call);
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("payment processor did not answer within {}", timeout);
            return PaymentProvider.AuthorizationResult.failed(PaymentProvider.PROCESSOR_TIMEOUT);
        } catch (ExecutionException e) {
            log.warn("payment processor call failed", e.getCause() != null ? e.getCause() : e);
            return PaymentProvider.AuthorizationResult.failed(PaymentProvider.PROCESSOR_ERROR);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted waiting for the payment processor", e);
        }
    }

    @Override
    public Payment reauthorizePayment(ReauthorizePaymentInput input) {

        log.debug("Request reauthorizePayment: {}", input);

        // P-11 A: FAILED -> AUTHORIZATION_REQUESTED with attemptCount + 1, committed in its own transaction before the
        // processor call; the Payment is loaded inside it, so the caller never holds a copy older than that commit.
        // The backoff was waited before this call (PaymentRetryBackoff, in the PaymentRetried listener).
        var requested = new boolean[] {false};
        var payment = transactions.requiringNew(() -> {
            var found = paymentRepository.findByOrderId(input.getOrderId());
            if (found.isEmpty() || !canReauthorize(found.get(), input)) {
                return found.orElse(null);
            }
            var current = found.get();
            current.setAttemptCount(current.getAttemptCount() + 1);
            current.setStatus(PaymentStatus.AUTHORIZATION_REQUESTED);
            requested[0] = true;
            return paymentRepository.save(current);
        });
        if (payment == null) {
            // P-12 A: no Payment for the order; nothing to reauthorize, no event
            log.debug("reauthorizePayment: no payment for order {}", input.getOrderId());
            return null;
        }
        if (!requested[0]) {
            return payment;
        }

        PaymentTransitions.ensureCanReauthorizePayment(payment);
        var request = new PaymentProvider.AuthorizationRequest(
                payment.getOrderId(),
                payment.getPaymentMethodId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getAttemptCount());
        var result = callProcessor(() -> paymentProvider.authorize(request));
        return saveOutcome(payment, result);
    }

    /**
     * Only FAILED at input.attemptCount, below the attempt limit, is reauthorized; anything else is a redelivered or
     * stale PaymentRetried: a no-op with no event.
     */
    private boolean canReauthorize(Payment payment, ReauthorizePaymentInput input) {
        if (payment.getStatus() == PaymentStatus.FAILED
                && Objects.equals(input.getAttemptCount(), payment.getAttemptCount())
                && payment.getAttemptCount() < flowProperties.payments().maxAttempts()) {
            return true;
        }
        log.debug(
                "reauthorizePayment no-op, payment {} at attempt {}, input attempt {}: {}",
                payment.getStatus(),
                payment.getAttemptCount(),
                input.getAttemptCount(),
                input.getOrderId());
        return false;
    }

    @Override
    public Payment retryPayment(RetryPaymentInput input) {

        log.debug("Request retryPayment: {}", input);

        var found = paymentRepository.findByOrderId(input.getOrderId());
        if (found.isEmpty()) {
            // P-12 A: no Payment for the order; nothing to retry, no event
            log.debug("retryPayment: no payment for order {}", input.getOrderId());
            return null;
        }
        var payment = found.get();
        if (payment.getStatus() != PaymentStatus.FAILED
                || !Objects.equals(input.getAttemptCount(), payment.getAttemptCount())) {
            // redelivery or stale PaymentFailed: the payment moved on or failed another attempt; no event
            log.debug(
                    "retryPayment no-op, payment {} at attempt {}, input attempt {}: {}",
                    payment.getStatus(),
                    payment.getAttemptCount(),
                    input.getAttemptCount(),
                    input.getOrderId());
            return payment;
        }
        PaymentTransitions.ensureCanRetryPayment(payment);

        if (payment.getAttemptCount() >= flowProperties.payments().maxAttempts()) {
            // retry-exhausted: attempt limit reached, the order moves to cancellation
            payment.setStatus(PaymentStatus.RETRY_EXHAUSTED);
            payment = paymentRepository.save(payment);
            eventPublisher.onPaymentRetryExhausted(eventsMapper
                    .asPaymentRetryExhausted(payment)
                    .setReason(payment.getFailureReason())
                    .setExhaustedAt(Instant.now(clock)));
            return payment;
        }
        // retried: stays FAILED; attemptCount is incremented by reauthorizePayment, not here
        payment = paymentRepository.save(payment);
        eventPublisher.onPaymentRetried(
                eventsMapper.asPaymentRetried(payment).setRetriedAt(Instant.now(clock)));
        return payment;
    }

    @Override
    public Payment capturePayment(CapturePaymentInput input) {

        log.debug("Request capturePayment: {}", input);

        var payment = paymentRepository
                .findByOrderId(input.getOrderId())
                .orElseThrow(() -> new java.util.NoSuchElementException("Payment not found"));
        if (payment.getStatus() == PaymentStatus.CAPTURED
                || payment.getStatus() == PaymentStatus.CAPTURE_FAILED
                || payment.getStatus() == PaymentStatus.VOIDED) {
            // redelivery of FulfillmentScheduled: no provider call, no event
            log.debug("capturePayment no-op, payment of order {} is {}", input.getOrderId(), payment.getStatus());
            return payment;
        }
        PaymentTransitions.ensureCanCapturePayment(payment);
        var result = paymentProvider.capture(new PaymentProvider.CaptureRequest(
                payment.getOrderId(),
                payment.getPaymentMethodId(),
                payment.getProviderReference(),
                payment.getAmount(),
                payment.getCurrency()));
        if (result.captured()) {
            payment.setStatus(PaymentStatus.CAPTURED);
            payment.setCapturedAt(Instant.now(clock));
            payment = paymentRepository.save(payment);
            eventPublisher.onPaymentCaptured(eventsMapper.asPaymentCaptured(payment));
        } else {
            // the authorization stays held; PaymentCaptureFailed drives voidPayment
            var failedAt = Instant.now(clock);
            payment.setStatus(PaymentStatus.CAPTURE_FAILED);
            payment.setFailureReason(result.reason());
            payment = paymentRepository.save(payment);
            eventPublisher.onPaymentCaptureFailed(eventsMapper
                    .asPaymentCaptureFailed(payment)
                    .setReason(result.reason())
                    .setFailedAt(failedAt));
        }
        return payment;
    }

    @Override
    public Payment voidPayment(VoidPaymentInput input) {

        log.debug("Request voidPayment: {}", input);

        var found = paymentRepository.findByOrderId(input.getOrderId());
        if (found.isEmpty()) {
            // no Payment for the order: nothing to void, no event
            log.debug("voidPayment: no payment for order {}", input.getOrderId());
            return null;
        }
        var payment = found.get();
        if (payment.getStatus() != PaymentStatus.AUTHORIZED && payment.getStatus() != PaymentStatus.CAPTURE_FAILED) {
            // redelivery or nothing to void (AUTHORIZATION_REQUESTED, FAILED, VOIDED...): no provider call, no event
            log.debug("voidPayment no-op, payment of order {} is {}", input.getOrderId(), payment.getStatus());
            return payment;
        }
        var wasAuthorized = payment.getStatus() == PaymentStatus.AUTHORIZED;
        PaymentTransitions.ensureCanVoidPayment(payment);
        var result = paymentProvider.voidAuthorization(new PaymentProvider.VoidRequest(
                payment.getOrderId(),
                payment.getPaymentMethodId(),
                payment.getProviderReference(),
                input.getReason()));
        if (!result.voided()) {
            // ops own VOID_FAILED (the order is cancelled anyway): failureReason keeps the void input reason,
            // the provider refusal is only logged
            log.warn("voidPayment: provider refused to void order {}: {}", input.getOrderId(), result.reason());
            payment.setStatus(PaymentStatus.VOID_FAILED);
            payment.setVoidFailedAt(Instant.now(clock));
            payment.setFailureReason(input.getReason());
            payment = paymentRepository.save(payment);
            eventPublisher.onPaymentVoidFailed(eventsMapper.asPaymentVoidFailed(payment));
            return payment;
        }
        payment.setStatus(PaymentStatus.VOIDED);
        payment.setVoidedAt(Instant.now(clock));
        if (wasAuthorized) {
            // voided after a successful authorization: the void reason is kept; after CAPTURE_FAILED the capture failure reason stays
            payment.setFailureReason(input.getReason());
        }
        payment = paymentRepository.save(payment);
        eventPublisher.onPaymentVoided(
                eventsMapper.asPaymentVoided(payment).setReason(input.getReason()));
        return payment;
    }

    @Override
    public GetPaymentStatusResult getPaymentStatus(GetPaymentStatusInput input) {

        log.debug("Request getPaymentStatus: {}", input);

        // read only: STARTED for any existing Payment (AUTHORIZATION_REQUESTED included), NO_PAYMENT otherwise
        return paymentRepository
                .findByOrderId(input.getOrderId())
                .map(payment -> new GetPaymentStatusResult()
                        .setOutcome(GetPaymentStatusOutcome.STARTED)
                        .setStarted(new PaymentStartedResult()
                                .setOrderId(payment.getOrderId())
                                .setStatus(payment.getStatus())))
                .orElseGet(() -> new GetPaymentStatusResult()
                        .setOutcome(GetPaymentStatusOutcome.NO_PAYMENT)
                        .setNoPayment(new NoPaymentResult().setOrderId(input.getOrderId())));
    }
}
