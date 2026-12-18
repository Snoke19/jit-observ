package com.observe.shared.pagination;

public record PageRequest(int limit, int offset) {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 500;

    public PageRequest {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        if (limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must not exceed " + MAX_LIMIT + ": " + limit);
        }
        if (offset < 0) {
            throw new IllegalArgumentException("offset must not be negative: " + offset);
        }
    }

    public static PageRequest of(int limit, int offset) {
        return new PageRequest(limit, offset);
    }

    public static PageRequest from(String limitParam, String offsetParam) {
        int limit = parseOrDefault(limitParam, DEFAULT_LIMIT, "limit");
        int offset = parseOrDefault(offsetParam, 0, "offset");
        return new PageRequest(limit, offset);
    }

    private static int parseOrDefault(String raw, int defaultValue, String name) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + name + ": " + raw, e);
        }
    }
}