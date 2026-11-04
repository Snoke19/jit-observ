package com.observe.shared.transaction;

import java.util.Objects;
import java.util.function.Supplier;

public interface TransactionManager {

    <T> T execute(Supplier<T> work);

    default void executeWithoutResult(Runnable work) {
        Objects.requireNonNull(work, "work");
        execute(() -> {
            work.run();
            return null;
        });
    }
}
