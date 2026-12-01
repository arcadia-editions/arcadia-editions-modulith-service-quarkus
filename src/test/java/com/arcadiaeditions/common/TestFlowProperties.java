package com.arcadiaeditions.common;

import java.time.Duration;

/** FlowProperties for in-memory tests (no config): the defaults of application.properties, processor timeout settable. */
public final class TestFlowProperties {

    private TestFlowProperties() {}

    public static FlowProperties defaults() {
        return withProcessorTimeout(Duration.ofSeconds(30));
    }

    public static FlowProperties withProcessorTimeout(Duration processorTimeout) {
        FlowProperties.Payments.Retry retry = new FlowProperties.Payments.Retry() {
            public Duration firstBackoff() {
                return Duration.ofSeconds(5);
            }

            public Duration secondBackoff() {
                return Duration.ofSeconds(15);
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
        return new FlowProperties() {
            public Payments payments() {
                return payments;
            }

            public Reservation reservation() {
                return reservation;
            }
        };
    }
}
