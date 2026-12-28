package com.observe.infrastructure.jitlog.parser.execution;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Single process-wide mutual-exclusion boundary for JITWatch 1.7.0 operations
 * that read or mutate its static state.
 *
 * <p>All operations in this list must run through this class, on the same
 * monitor:</p>
 * <ul>
 *     <li>{@code ILogParser.processLogFile}: parsing resets the static
 *     {@code SourceMapper}, replaces the static {@code ClassUtil} class loader
 *     and reads/writes {@code HotSpotLogParser}'s static architecture.</li>
 *     <li>{@code BytecodeLoader.fetchBytecodeForClass}: bytecode loading
 *     mutates the static {@code SourceMapper} map and lazily initializes
 *     {@code ReflectionJavap}'s static fields.</li>
 * </ul>
 *
 * <p>Ordinary extraction, DTO mapping, report serialization and filesystem
 * scanning must stay outside this lock.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitWatchProcessLock {

    private static final Object LOCK = new Object();

    public static void run(Runnable operation) {
        Objects.requireNonNull(operation, "operation");
        call(() -> {
            operation.run();
            return null;
        });
    }

    public static <T> T call(Supplier<T> operation) {
        Objects.requireNonNull(operation, "operation");
        synchronized (LOCK) {
            return operation.get();
        }
    }
}
