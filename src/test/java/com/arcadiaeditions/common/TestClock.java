package com.arcadiaeditions.common;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/** Fixed test "now" (data.sql header): 2026-10-14T10:00:00Z. */
@ApplicationScoped
public class TestClock {

    public static final Instant NOW = Instant.parse("2026-10-14T10:00:00Z");

    public static Clock fixed() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    @Produces
    @Alternative
    @Priority(1)
    @ApplicationScoped
    public Clock clock() {
        return fixed();
    }
}
