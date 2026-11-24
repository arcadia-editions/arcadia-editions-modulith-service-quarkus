package com.arcadiaeditions.payments.processing.application.service;

import com.arcadiaeditions.payments.processing.application.port.driven.event.*;
import com.arcadiaeditions.payments.processing.application.port.driven.jpa.*;
import com.arcadiaeditions.payments.processing.application.port.driving.*;
import com.arcadiaeditions.payments.processing.application.port.driving.dto.*;
import com.arcadiaeditions.payments.processing.application.service.mapper.*;
import com.arcadiaeditions.payments.processing.domain.*;
import com.arcadiaeditions.payments.processing.domain.event.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;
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

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Inject
    public PaymentsProcessingServiceImpl(
            PaymentRepository paymentRepository,
            PaymentsProcessingServiceMapper paymentsProcessingServiceMapper,
            EventPublisher eventPublisher,
            EventsMapper eventsMapper) {

        this.paymentRepository = paymentRepository;

        this.paymentsProcessingServiceMapper = paymentsProcessingServiceMapper;

        this.eventPublisher = eventPublisher;
        this.eventsMapper = eventsMapper;
    }

    @Override
    public Payment authorizePayment(AuthorizePaymentInput input) {

        log.debug("Request authorizePayment: {}", input);

        // TODO CUSTOM_REQUIRED: load the Payment this transition applies to, e.g. by a correlation key in the input
        Payment foundPayment = java.util.List.<Payment>of().stream()
                .findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("Payment not found"));
        PaymentTransitions.ensureCanAuthorizePayment(foundPayment);
        paymentsProcessingServiceMapper.update(foundPayment, input);
        // TODO CUSTOM_REQUIRED: call foundPayment.setStatus(...) with one of AUTHORIZED, DECLINED, FAILED
        var saved = paymentRepository.save(foundPayment);
        // emit events
        eventPublisher.onPaymentAuthorized(eventsMapper.asPaymentAuthorized(saved));
        eventPublisher.onPaymentDeclined(eventsMapper.asPaymentDeclined(saved));
        eventPublisher.onPaymentFailed(eventsMapper.asPaymentFailed(saved));
        return saved;
    }

    @Override
    public Payment reauthorizePayment(ReauthorizePaymentInput input) {

        log.debug("Request reauthorizePayment: {}", input);

        // TODO CUSTOM_REQUIRED: load the Payment this transition applies to, e.g. by a correlation key in the input
        Payment foundPayment = java.util.List.<Payment>of().stream().findFirst().orElse(null);
        if (foundPayment == null) {
            return null;
        }
        PaymentTransitions.ensureCanReauthorizePayment(foundPayment);
        paymentsProcessingServiceMapper.update(foundPayment, input);
        // TODO CUSTOM_REQUIRED: call foundPayment.setStatus(...) with one of AUTHORIZED, DECLINED, FAILED
        var saved = paymentRepository.save(foundPayment);
        // emit events
        eventPublisher.onPaymentAuthorized(eventsMapper.asPaymentAuthorized(saved));
        eventPublisher.onPaymentDeclined(eventsMapper.asPaymentDeclined(saved));
        eventPublisher.onPaymentFailed(eventsMapper.asPaymentFailed(saved));
        return saved;
    }

    @Override
    public Payment retryPayment(RetryPaymentInput input) {

        log.debug("Request retryPayment: {}", input);

        // TODO CUSTOM_REQUIRED: load the Payment this transition applies to, e.g. by a correlation key in the input
        Payment foundPayment = java.util.List.<Payment>of().stream().findFirst().orElse(null);
        if (foundPayment == null) {
            return null;
        }
        PaymentTransitions.ensureCanRetryPayment(foundPayment);
        paymentsProcessingServiceMapper.update(foundPayment, input);
        // TODO CUSTOM_REQUIRED: call foundPayment.setStatus(...) with one of FAILED, RETRY_EXHAUSTED
        var saved = paymentRepository.save(foundPayment);
        // emit events
        eventPublisher.onPaymentRetried(eventsMapper.asPaymentRetried(saved));
        eventPublisher.onPaymentRetryExhausted(eventsMapper.asPaymentRetryExhausted(saved));
        return saved;
    }

    @Override
    public Payment capturePayment(CapturePaymentInput input) {

        log.debug("Request capturePayment: {}", input);

        // TODO CUSTOM_REQUIRED: load the Payment this transition applies to, e.g. by a correlation key in the input
        Payment foundPayment = java.util.List.<Payment>of().stream()
                .findFirst()
                .orElseThrow(() -> new java.util.NoSuchElementException("Payment not found"));
        PaymentTransitions.ensureCanCapturePayment(foundPayment);
        paymentsProcessingServiceMapper.update(foundPayment, input);
        // TODO CUSTOM_REQUIRED: call foundPayment.setStatus(...) with one of CAPTURED, CAPTURE_FAILED
        var saved = paymentRepository.save(foundPayment);
        // emit events
        eventPublisher.onPaymentCaptured(eventsMapper.asPaymentCaptured(saved));
        eventPublisher.onPaymentCaptureFailed(eventsMapper.asPaymentCaptureFailed(saved));
        return saved;
    }

    @Override
    public Payment voidPayment(VoidPaymentInput input) {

        log.debug("Request voidPayment: {}", input);

        // TODO CUSTOM_REQUIRED: load the Payment this transition applies to, e.g. by a correlation key in the input
        Payment foundPayment = java.util.List.<Payment>of().stream().findFirst().orElse(null);
        if (foundPayment == null) {
            return null;
        }
        PaymentTransitions.ensureCanVoidPayment(foundPayment);
        paymentsProcessingServiceMapper.update(foundPayment, input);
        // TODO CUSTOM_REQUIRED: call foundPayment.setStatus(...) with one of VOIDED, VOID_FAILED
        var saved = paymentRepository.save(foundPayment);
        // emit events
        eventPublisher.onPaymentVoided(eventsMapper.asPaymentVoided(saved));
        eventPublisher.onPaymentVoidFailed(eventsMapper.asPaymentVoidFailed(saved));
        return saved;
    }

    @Override
    public GetPaymentStatusResult getPaymentStatus(GetPaymentStatusInput input) {

        log.debug("Request getPaymentStatus: {}", input);

        var payment = paymentsProcessingServiceMapper.update(new Payment(), input);
        // TODO: implement this method
        return paymentsProcessingServiceMapper.asGetPaymentStatusResult(payment);
    }
}
