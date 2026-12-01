package com.arcadiaeditions.common;

import static org.junit.jupiter.api.Assertions.*;

import com.arcadiaeditions.catalog.products.domain.InventoryTrackingMode;
import com.arcadiaeditions.catalog.products.domain.Product;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.TransactionSynchronizationRegistry;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

/**
 * Listeners run like Spring Modulith {@code @ApplicationModuleListener} (board T-05): after the publisher's commit, off
 * the publishing thread, each in its own transaction; a failure is logged and does not roll back the publisher.
 */
@QuarkusTest
class AsyncListenersTest {

    record ListenerTestEvent(String sku, boolean fail) {}

    record Published(String thread, Object txKey) {}

    @ApplicationScoped
    static class Publisher {
        @Inject
        EntityManager em;

        @Inject
        Event<ListenerTestEvent> events;

        @Inject
        TransactionSynchronizationRegistry tsr;

        @Transactional
        Published publish(ListenerTestEvent event) {
            em.persist(product(event.sku()));
            events.fire(event);
            return new Published(Thread.currentThread().getName(), tsr.getTransactionKey());
        }
    }

    @ApplicationScoped
    static class SlowOrFailingListener {
        @Inject
        AsyncListeners asyncListeners;

        @Inject
        EntityManager em;

        @Inject
        TransactionSynchronizationRegistry tsr;

        // static: a client proxy hides instance fields from the test
        static volatile CountDownLatch started;
        static volatile CountDownLatch release;
        static volatile CompletableFuture<Void> run;
        static volatile String thread;
        static volatile Object txKey;
        static volatile boolean sawPublisherRow;
        static volatile boolean finished;

        static void reset() {
            started = new CountDownLatch(1);
            release = new CountDownLatch(1);
            run = null;
            thread = null;
            txKey = null;
            sawPublisherRow = false;
            finished = false;
        }

        void on(@Observes(during = TransactionPhase.AFTER_SUCCESS) ListenerTestEvent event) {
            run = asyncListeners.run("SlowOrFailingListener.on", event, () -> {
                thread = Thread.currentThread().getName();
                txKey = tsr.getTransactionKey();
                sawPublisherRow = !findBySku(em, event.sku()).isEmpty();
                em.persist(product(event.sku() + "-listener"));
                em.flush();
                started.countDown();
                if (event.fail()) {
                    throw new IllegalStateException("listener failure on purpose");
                }
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                finished = true;
            });
        }
    }

    @Inject
    Publisher publisher;

    @Inject
    EntityManager em;

    @Test
    void publisherReturnsBeforeSlowListenerFinishes_listenerRunsAfterCommitOffThreadInOwnTransaction()
            throws Exception {
        SlowOrFailingListener.reset();
        var published = publisher.publish(new ListenerTestEvent("SKU-T05-SLOW", false));

        assertTrue(SlowOrFailingListener.started.await(10, TimeUnit.SECONDS), "listener started");
        assertFalse(SlowOrFailingListener.finished, "publisher returned while the slow listener is still running");
        SlowOrFailingListener.release.countDown();
        SlowOrFailingListener.run.get(10, TimeUnit.SECONDS);

        assertTrue(SlowOrFailingListener.finished);
        assertNotEquals(published.thread(), SlowOrFailingListener.thread, "off the publishing thread");
        assertNotNull(SlowOrFailingListener.txKey, "listener runs in a transaction");
        assertNotEquals(published.txKey(), SlowOrFailingListener.txKey, "its own transaction");
        assertTrue(SlowOrFailingListener.sawPublisherRow, "runs after the publisher's commit");
        assertEquals(1, countBySku("SKU-T05-SLOW-listener"), "listener transaction committed");
    }

    @Test
    void listenerFailureIsLoggedAndDoesNotRollBackThePublisher() throws Exception {
        var logged = new CopyOnWriteArrayList<LogRecord>();
        var handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.SEVERE.intValue()) {
                    logged.add(record);
                }
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        var logger = Logger.getLogger(AsyncListeners.class.getName());
        logger.addHandler(handler);
        try {
            SlowOrFailingListener.reset();
            publisher.publish(new ListenerTestEvent("SKU-T05-FAIL", true));
            assertTrue(SlowOrFailingListener.started.await(10, TimeUnit.SECONDS), "listener started");
            SlowOrFailingListener.run.get(10, TimeUnit.SECONDS); // failure handled, not propagated

            assertEquals(1, countBySku("SKU-T05-FAIL"), "publisher committed");
            assertEquals(0, countBySku("SKU-T05-FAIL-listener"), "listener transaction rolled back");
            assertFalse(logged.isEmpty(), "failure logged");
            assertTrue(logged.stream().anyMatch(r -> r.getThrown() instanceof IllegalStateException));
        } finally {
            logger.removeHandler(handler);
        }
    }

    long countBySku(String sku) {
        return QuarkusTransaction.requiringNew().call(() -> findBySku(em, sku).size());
    }

    static List<Product> findBySku(EntityManager em, String sku) {
        return em.createQuery("select p from Product p where p.sku = :sku", Product.class)
                .setParameter("sku", sku)
                .getResultList();
    }

    static Product product(String sku) {
        return new Product()
                .setSku(sku)
                .setName("T-05 " + sku)
                .setPrice(BigDecimal.ONE)
                .setCurrency("EUR")
                .setEditionSize(1)
                .setTrackingMode(InventoryTrackingMode.QUANTITY);
    }
}
