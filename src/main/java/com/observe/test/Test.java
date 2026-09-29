package com.observe.test;

public class Test {

    public static void main(String[] args) throws Exception {

        long warmupIterations = 5_000_000L;
        long measuredIterations = 20_000_000L;

        DiscountStrategy[] strategies = {
            new FixedDiscount(50),
            new PercentDiscount(0.10),
            new NoDiscount()
        };

        int[] weights = {68, 29, 3};

        // Phase 1: Warmup
        System.out.println("Starting warmup...");

        double warmupSink = run(
            strategies,
            weights,
            warmupIterations
        );

        System.out.println(
            "Warmup complete. Sink: " + warmupSink
        );

        // Give the JVM/JIT some time to finish compilation
        Thread.sleep(2_000);

        // Phase 2: Measured run
        System.out.println("Starting measured run...");

        long start = System.nanoTime();

        double sink = run(
            strategies,
            weights,
            measuredIterations
        );

        long elapsed = System.nanoTime() - start;

        double seconds = elapsed / 1e9;
        double opsPerSecond = measuredIterations / seconds;

        System.out.printf(
            "Done. %,d iterations in %.2f s (%,.0f ops/s)%n",
            measuredIterations,
            seconds,
            opsPerSecond
        );

        System.out.println("Sink: " + sink);

        // Give JITWatch/HotSpot time to finish writing the log.
        Thread.sleep(5_000);

        System.out.println("Application finished.");
    }

    private static double run(
        DiscountStrategy[] strategies,
        int[] weights,
        long iterations) {

        double sink = 0;

        for (long i = 0; i < iterations; i++) {

            int idx = pick(
                strategies,
                weights,
                i
            );

            Order order = new Order(
                i,
                100 + (i % 5000),
                "books"
            );

            PriceCalculator calc =
                new PriceCalculator(strategies[idx]);

            sink += calc.calculate(order);
        }

        return sink;
    }

    private static int pick(
        DiscountStrategy[] strategies,
        int[] weights,
        long i) {

        int r = (int) (i % 100);

        if (r < weights[0]) {
            return 0;
        }

        if (r < weights[0] + weights[1]) {
            return 1;
        }

        return 2;
    }
}