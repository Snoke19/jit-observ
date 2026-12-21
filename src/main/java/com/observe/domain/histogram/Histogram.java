package com.observe.domain.histogram;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Aggregates a value->count map into a fixed number of equal-width bins,
 * same semantics as a standard histogram (e.g. numpy.histogram): the full
 * [min, max] range is divided into {@code binCount} intervals of width
 * {@code (max - min + 1) / binCount}, and each raw value's count is added to
 * the bin it falls into. Empty bins are omitted. Each returned bin is
 * reported at its rounded center, not at an exact sample value (e.g. values
 * 0 and 100 with 5 bins become centers 10 and 91). Bounds the response size
 * to at most {@code binCount} points regardless of how many distinct raw
 * values existed. When all values are equal, a single bin centered on that
 * value is returned.
 */
public class Histogram {

    private Histogram() {
    }

    static List<HistogramBin> bin(Map<Long, Long> countByValue, int binCount) {
        if (countByValue.isEmpty()) {
            return List.of();
        }

        long min = countByValue.keySet().stream().mapToLong(Long::longValue).min().orElseThrow();
        long max = countByValue.keySet().stream().mapToLong(Long::longValue).max().orElseThrow();

        if (min == max) {
            long total = countByValue.values().stream().mapToLong(Long::longValue).sum();
            return List.of(new HistogramBin(min, total));
        }

        double width = (max - min + 1) / (double) binCount;
        Map<Integer, Long> sums = new TreeMap<>();

        for (Map.Entry<Long, Long> entry : countByValue.entrySet()) {
            int bin = (int) Math.min(binCount - 1, Math.floor((entry.getKey() - min) / width));
            sums.merge(bin, entry.getValue(), Long::sum);
        }

        return sums.entrySet().stream()
            .map(e -> new HistogramBin(Math.round(min + (e.getKey() + 0.5) * width), e.getValue()))
            .toList();
    }

    record HistogramBin(long center, long count) {
    }
}
