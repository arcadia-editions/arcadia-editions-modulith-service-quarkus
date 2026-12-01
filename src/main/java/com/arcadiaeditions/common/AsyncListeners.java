package com.arcadiaeditions.common;

import com.arcadiaeditions.common.AsyncListeners;
import io.quarkus.arc.Arc;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.eclipse.microprofile.context.ManagedExecutor;
import org.eclipse.microprofile.context.ThreadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs cross-context event listeners like Spring Modulith {@code @ApplicationModuleListener}.
 *
 * <p>Called from an {@code @Observes(during = TransactionPhase.AFTER_SUCCESS)} observer (after the publisher's commit;
 * never on rollback; at once when there is no transaction), it hands the work to a {@link ManagedExecutor}: off the
 * publishing thread, so the publisher (e.g. POST start-checkout) answers without waiting for the flow, with a fresh
 * request context and its own transaction ({@code REQUIRES_NEW}). Nothing of the publisher's thread is propagated (no
 * JTA transaction, no request context). A failure rolls back the listener's transaction only and is logged: delivery is
 * at-most-once (no event publication registry); use an outbox when a listener must not be lost.
 */
@ApplicationScoped
public class AsyncListeners {

    private static final Logger log = LoggerFactory.getLogger(AsyncListeners.class);

    private final ManagedExecutor executor = ManagedExecutor.builder()
            .propagated(ThreadContext.NONE)
            .cleared(ThreadContext.ALL_REMAINING)
            .build();

    /**
     * Runs {@code work} asynchronously in its own transaction.
     *
     * @param listener name of the listener, for the log
     * @param event the event being handled, for the log
     * @return completes when the listener has finished; never completes exceptionally (failures are logged)
     */
    public CompletableFuture<Void> run(String listener, Object event, Runnable work) {
        return executor.runAsync(() -> inRequestContext(() -> QuarkusTransaction.requiringNew().run(work)))
                .exceptionally(failure -> {
                    var cause = failure instanceof CompletionException && failure.getCause() != null
                            ? failure.getCause()
                            : failure;
                    log.error("Listener {} failed on {}", listener, event, cause);
                    return null;
                });
    }

    private static void inRequestContext(Runnable work) {
        var requestContext = Arc.container().requestContext();
        requestContext.activate();
        try {
            work.run();
        } finally {
            requestContext.terminate();
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
