package com.observe.shared.transaction;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Executes work transactionally. Implementations that support nesting must
 * document whether nested work joins, creates a savepoint, or starts a new
 * transaction.
 */
public interface TransactionManager {

    /**
     * Executes the work in a transaction. The SQLite implementation uses
     * REQUIRED semantics: nested calls join the active transaction, and a
     * nested failure marks it rollback-only even if the caller catches it.
     */
    <T> T execute(Supplier<T> work);

    default void executeWithoutResult(Runnable work) {
        Objects.requireNonNull(work, "work");
        execute(() -> {
            work.run();
            return null;
        });
    }
}
