package com.arcadiaeditions.common;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import java.time.Duration;

/** Tunables of place-order-flow (ZFL: 3 attempts, 30s each, 5s/15s backoff, 10 minute reservation window). */
@ConfigMapping(prefix = "arcadia")
public interface FlowProperties {

    Payments payments();

    Reservation reservation();

    Timers timers();

    interface Payments {

        @WithDefault("3")
        int maxAttempts();

        Retry retry();

        Processor processor();

        interface Retry {
            @WithDefault("PT5S")
            Duration firstBackoff();

            @WithDefault("PT15S")
            Duration secondBackoff();
        }

        interface Processor {
            @WithDefault("PT30S")
            Duration timeout();
        }
    }

    interface Reservation {
        @WithDefault("PT10M")
        Duration window();
    }

    /** Polling timers (quarkus-scheduler {@code every}): a duration such as {@code 30s}, or {@code off}. */
    interface Timers {

        ReservationExpired reservationExpired();

        interface ReservationExpired {
            @WithDefault("30s")
            String every();
        }
    }
}
