package com.arcadiaeditions.common;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.function.Supplier;

/**
 * Runs work in its own transaction, committed before returning, apart from the caller's transaction (CDI interceptor).
 * Constructed with {@code new} outside the container (in-memory tests), it simply runs the work.
 */
@ApplicationScoped
public class Transactions {

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public <T> T requiringNew(Supplier<T> work) {
        return work.get();
    }
}
