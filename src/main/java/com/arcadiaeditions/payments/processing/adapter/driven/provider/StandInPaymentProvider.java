package com.arcadiaeditions.payments.processing.adapter.driven.provider;

import com.arcadiaeditions.payments.processing.application.port.driven.provider.PaymentProvider;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Deterministic stand-in for the payment processor (data.sql assumptions): the decision is forced by the
 * paymentMethodId. Triggers: pm_decline (declined card_declined), pm_fail_once (first attempt fails
 * processor_unavailable), pm_fail_always (every attempt fails processor_unavailable), pm_capture_fail (capture refused
 * capture_rejected), pm_void_fail (void refused void_rejected); any other value is the happy path. Provider references:
 * STANDIN-{orderId}, STANDIN-CAPFAIL-{orderId} for pm_capture_fail.
 */
@ApplicationScoped
@org.jmolecules.architecture.hexagonal.SecondaryAdapter
public class StandInPaymentProvider implements PaymentProvider {

    public static final String PM_DECLINE = "pm_decline";
    public static final String PM_FAIL_ONCE = "pm_fail_once";
    public static final String PM_FAIL_ALWAYS = "pm_fail_always";
    public static final String PM_CAPTURE_FAIL = "pm_capture_fail";
    public static final String PM_VOID_FAIL = "pm_void_fail";

    static final String REFERENCE_PREFIX = "STANDIN-";
    static final String CAPTURE_FAIL_REFERENCE_PREFIX = "STANDIN-CAPFAIL-";

    @Override
    public AuthorizationResult authorize(AuthorizationRequest request) {
        var method = request.paymentMethodId();
        if (PM_DECLINE.equals(method)) {
            return AuthorizationResult.declined(CARD_DECLINED);
        }
        if (PM_FAIL_ALWAYS.equals(method) || (PM_FAIL_ONCE.equals(method) && request.attempt() <= 1)) {
            return AuthorizationResult.failed(PROCESSOR_UNAVAILABLE);
        }
        var prefix = PM_CAPTURE_FAIL.equals(method) ? CAPTURE_FAIL_REFERENCE_PREFIX : REFERENCE_PREFIX;
        return AuthorizationResult.authorized(prefix + request.orderId());
    }

    @Override
    public CaptureResult capture(CaptureRequest request) {
        if (PM_CAPTURE_FAIL.equals(request.paymentMethodId())
                || (request.providerReference() != null
                        && request.providerReference().startsWith(CAPTURE_FAIL_REFERENCE_PREFIX))) {
            return new CaptureResult(false, CAPTURE_REJECTED);
        }
        return new CaptureResult(true, null);
    }

    @Override
    public VoidResult voidAuthorization(VoidRequest request) {
        if (PM_VOID_FAIL.equals(request.paymentMethodId())) {
            return new VoidResult(false, VOID_REJECTED);
        }
        return new VoidResult(true, null);
    }
}
