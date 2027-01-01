package com.observe.shared.pagination;

public record PageRequest(int limit, int offset, String sort, SortDirection direction) {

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
        sort = sort == null || sort.isBlank() ? null : sort.trim();
        direction = direction == null ? SortDirection.ASC : direction;
    }

    public PageRequest(int limit, int offset) {
        this(limit, offset, null, SortDirection.ASC);
    }

    public static PageRequest of(int limit, int offset) {
        return new PageRequest(limit, offset);
    }

    public static PageRequest of(int limit, int offset, String sort, SortDirection direction) {
        return new PageRequest(limit, offset, sort, direction);
    }

    public static PageRequest from(String limitParam, String offsetParam) {
        return from(limitParam, offsetParam, null, null);
    }

    public static PageRequest from(String limitParam,
                                   String offsetParam,
                                   String sortParam,
                                   String directionParam) {
        int limit = parseOrDefault(limitParam, DEFAULT_LIMIT, "limit");
        int offset = parseOrDefault(offsetParam, 0, "offset");
        String sort = sortParam == null || sortParam.isBlank() ? null : sortParam.trim();
        SortDirection direction = SortDirection.parse(directionParam);
        return new PageRequest(limit, offset, sort, direction);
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
