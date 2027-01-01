package com.observe.infrastructure.jitlog.parser.execution;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitWatchProcessLockTest {

    @Test
    void serializes_concurrent_critical_sections() throws Exception {
        int threads = 4;
        int iterations = 500;
        int[] counter = {0};
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    for (int j = 0; j < iterations; j++) {
                        JitWatchProcessLock.run(() -> {
                            int current = counter[0];
                            Thread.yield();
                            counter[0] = current + 1;
                        });
                    }
                }));
            }

            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(counter[0]).isEqualTo(threads * iterations);
    }

    @Test
    void call_returns_value_and_propagates_failures() {
        String result = JitWatchProcessLock.call(() -> "ok");
        assertThat(result).isEqualTo("ok");

        assertThatThrownBy(() -> JitWatchProcessLock.call(() -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class).hasMessage("boom");

        assertThatThrownBy(() -> JitWatchProcessLock.run(null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> JitWatchProcessLock.call(null))
            .isInstanceOf(NullPointerException.class);
    }
}
