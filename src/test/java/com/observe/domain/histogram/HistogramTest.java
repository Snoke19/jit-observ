package com.observe.domain.histogram;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;


class HistogramTest {

    @Test
    void empty_dataset_produces_no_bins() {
        assertThat(Histogram.bin(Map.of(), 5)).isEmpty();
    }

    @Test
    void single_distinct_value_produces_one_bin_centered_on_it() {
        assertThat(Histogram.bin(Map.of(42L, 3L), 5))
            .extracting(Histogram.HistogramBin::center, Histogram.HistogramBin::count)
            .containsExactly(tuple(42L, 3L));
    }

    @Test
    void wide_range_reports_rounded_bin_centers_not_exact_values() {
        // 0 and 100 with 5 bins: width (100 - 0 + 1) / 5 = 20.2 -> centers 10 and 91.
        Map<Long, Long> samples = new TreeMap<>(Map.of(0L, 1L, 100L, 1L));

        assertThat(Histogram.bin(samples, 5))
            .extracting(Histogram.HistogramBin::center, Histogram.HistogramBin::count)
            .containsExactly(
                tuple(10L, 1L),
                tuple(91L, 1L)
            );
    }

    @Test
    void merges_samples_into_the_same_bin_and_omits_empty_bins() {
        // Values 0..9 into 2 bins of width 5: [0..4] -> center 3, [5..9] -> center 8.
        Map<Long, Long> samples = new TreeMap<>();
        for (long value = 0; value < 10; value++) {
            samples.put(value, 1L);
        }

        assertThat(Histogram.bin(samples, 2))
            .extracting(Histogram.HistogramBin::center, Histogram.HistogramBin::count)
            .containsExactly(
                tuple(3L, 5L),
                tuple(8L, 5L)
            );
    }

    @Test
    void highest_sample_stays_in_the_last_bin() {
        // Width 10/3: 0 lands in bin 0, 9 lands in the last bin (index 2); the empty middle bin is omitted.
        Map<Long, Long> samples = new TreeMap<>(Map.of(0L, 1L, 9L, 1L));

        assertThat(Histogram.bin(samples, 3))
            .extracting(Histogram.HistogramBin::center, Histogram.HistogramBin::count)
            .containsExactly(
                tuple(2L, 1L),
                tuple(8L, 1L)
            );
    }
}

