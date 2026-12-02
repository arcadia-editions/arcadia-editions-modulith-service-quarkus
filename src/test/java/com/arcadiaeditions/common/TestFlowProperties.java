package com.arcadiaeditions.common;

import java.time.Duration;

/** FlowProperties for in-memory tests (no config): the defaults of application.properties, processor timeout settable. */
public final class TestFlowProperties {

    private TestFlowProperties() {}

    public static FlowProperties defaults() {
        return withProcessorTimeout(Duration.ofSeconds(30));
    }

    public static FlowProperties withProcessorTimeout(Duration processorTimeout) {
        return of(processorTimeout, Duration.ofSeconds(5), Duration.ofSeconds(15));
    }

    /** The defaults, with the retry backoff before attempt 2 and before attempt 3 replaced. */
    public static FlowProperties withBackoff(Duration firstBackoff, Duration secondBackoff) {
        return of(Duration.ofSeconds(30), firstBackoff, secondBackoff);
    }

    private static FlowProperties of(Duration processorTimeout, Duration firstBackoff, Duration secondBackoff) {
        FlowProperties.Payments.Retry retry = new FlowProperties.Payments.Retry() {
            public Duration firstBackoff() {
                return firstBackoff;
            }

            public Duration secondBackoff() {
                return secondBackoff;
            }
        };
        FlowProperties.Payments.Processor processor = () -> processorTimeout;
        FlowProperties.Payments payments = new FlowProperties.Payments() {
            public int maxAttempts() {
                return 3;
            }

            public Retry retry() {
                return retry;
            }

            public Processor processor() {
                return processor;
            }
        };
        FlowProperties.Reservation reservation = () -> Duration.ofMinutes(10);
        FlowProperties.Timers.ReservationExpired reservationExpired = () -> "off";
        FlowProperties.Timers timers = () -> reservationExpired;
        return new FlowProperties() {
            public Payments payments() {
                return payments;
            }

            public Reservation reservation() {
                return reservation;
            }

            public Timers timers() {
                return timers;
            }
        };
    }
}
