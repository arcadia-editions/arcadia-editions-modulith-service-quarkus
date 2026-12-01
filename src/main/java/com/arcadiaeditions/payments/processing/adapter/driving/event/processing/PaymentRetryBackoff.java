package com.arcadiaeditions.payments.processing.adapter.driving.event.processing;

import com.arcadiaeditions.common.FlowProperties;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The backoff before a payment reattempt (ZFL header: 5 s before attempt 2, 15 s before attempt 3; FlowProperties
 * {@code arcadia.payments.retry.*}). The reattempt is scheduled on a timer, not slept: no request or listener thread
 * waits the backoff. The scheduled work must hand off at once (e.g. {@code AsyncListeners.run}), so the timer thread
 * is never held either.
 */
@ApplicationScoped
@org.jmolecules.architecture.hexagonal.PrimaryAdapter
public class PaymentRetryBackoff {

    private static final Logger log = LoggerFactory.getLogger(PaymentRetryBackoff.class);

    private final FlowProperties flowProperties;

    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("payment-retry-backoff").daemon().factory());

    @Inject
    public PaymentRetryBackoff(FlowProperties flowProperties) {
        this.flowProperties = flowProperties;
    }

    /** The backoff before {@code attempt}: none before the first, firstBackoff before 2, secondBackoff from 3 on. */
    public Duration before(int attempt) {
        if (attempt < 2) {
            return Duration.ZERO;
        }
        var retry = flowProperties.payments().retry();
        return attempt == 2 ? retry.firstBackoff() : retry.secondBackoff();
    }

    /** Runs {@code work} on the timer thread once the backoff before {@code attempt} has passed; returns at once. */
    public void schedule(int attempt, Runnable work) {
        var delay = before(attempt);
        timer.schedule(logged(attempt, work), Math.max(0, delay.toMillis()), TimeUnit.MILLISECONDS);
    }

    /** A scheduled task that throws is swallowed by its ScheduledFuture: log it, so a lost retry leaves a trace. */
    private static Runnable logged(int attempt, Runnable work) {
        return () -> {
            try {
                work.run();
            } catch (RuntimeException | Error e) {
                log.error("payment retry scheduled before attempt {} failed", attempt, e);
            }
        };
    }

    @PreDestroy
    public void shutdown() {
        timer.shutdownNow();
    }
}
