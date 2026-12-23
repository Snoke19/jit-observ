package com.observe.domain.histogram;

import com.observe.domain.histogram.Histogram.HistogramBin;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class HistogramTest {

    @Test
    void empty_dataset_produces_no_points() {
        assertThat(Histogram.aggregate(Map.of())).isEmpty();
    }

    @Test
    void single_distinct_value_produces_one_exact_point() {
        assertThat(Histogram.aggregate(Map.of(42L, 3L)))
            .extracting(HistogramBin::value, HistogramBin::count)
            .containsExactly(tuple(42L, 3L));
    }

    @Test
    void aggregates_each_distinct_value_exactly_in_ascending_order() {
        Map<Long, Long> samples = new HashMap<>();
        samples.put(15L, 1L);
        samples.put(7L, 3L);
        samples.put(1L, 2L);
        samples.put(12L, 1L);
        samples.put(2L, 1L);

        assertThat(Histogram.aggregate(samples))
            .extracting(HistogramBin::value, HistogramBin::count)
            .containsExactly(
                tuple(1L, 2L),
                tuple(2L, 1L),
                tuple(7L, 3L),
                tuple(12L, 1L),
                tuple(15L, 1L)
            );
    }
}
