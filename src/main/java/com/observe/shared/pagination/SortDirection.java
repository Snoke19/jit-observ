package com.observe.shared.pagination;

import java.util.Locale;

public enum SortDirection {
    ASC,
    DESC;

    public static SortDirection parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return ASC;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> ASC;
            case "desc" -> DESC;
            default -> throw new IllegalArgumentException(
                "Invalid sort direction: " + raw + " (expected asc or desc)"
            );
        };
    }
}
