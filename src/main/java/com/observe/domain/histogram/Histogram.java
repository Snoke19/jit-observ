package com.observe.domain.histogram;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Aggregates a value->count map into exact-value frequency points: each
 * distinct value becomes one point with its accumulated count, ordered by
 * value ascending. No range binning or empty buckets are produced.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class Histogram {

    static List<HistogramBin> aggregate(Map<Long, Long> countByValue) {
        return new TreeMap<>(countByValue).entrySet().stream()
            .map(entry -> new HistogramBin(entry.getKey(), entry.getValue()))
            .toList();
    }

    record HistogramBin(long value, long count) {
    }
}
