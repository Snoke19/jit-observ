package com.observe.workspace.session;

import com.observe.command.Options;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class ParseExecutor {

    private final ThreadPoolExecutor pool;
    private final SessionStore store;
    private final Options options;

    public ParseExecutor(SessionStore store, Options options, int threads, int queue) {
        if (threads < 1) throw new IllegalArgumentException("threads must be >= 1");
        if (queue < 1) throw new IllegalArgumentException("queue must be >= 1");
        this.store = store;
        this.options = options;

        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = r -> {
            Thread t = new Thread(r, "parse-" + counter.incrementAndGet());
            t.setDaemon(true);
            return t;
        };

        this.pool = new ThreadPoolExecutor(
            threads, threads, 30L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(queue),
            factory,
            new ThreadPoolExecutor.AbortPolicy());
    }

    public boolean submit(Session pending) {
        try {
            pool.submit(parseTask(pending));
            return true;
        } catch (RejectedExecutionException e) {
            return false;
        }
    }

    public int queued() {
        return pool.getQueue().size() + pool.getActiveCount();
    }

    public void shutdown() {
        pool.shutdown();

        try {
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Builds the task for one parse. Extracted from {@link #submit} so the
     * control flow is readable and the task can be unit-tested independently.
     *
     * <p>All exceptions are caught and recorded on the session — nothing is allowed
     * to reach the pool's uncaught-exception handler, where it would be invisible.
     */
    private Runnable parseTask(Session pending) {
        return () -> {
            store.update(pending.getId(), Session::running);
            try {
                Session done = SessionFactory.parse(pending.getId(), pending.getName(), pending.getSourcePath(), options);
                store.update(pending.getId(), current -> current.adoptOutcome(done));

            } catch (Exception e) {
                String message = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                store.update(pending.getId(), current -> current.failed(message));
            }
        };
    }
}