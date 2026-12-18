package com.observe.shared.pagination;

public record PaginationMeta(
    int limit,
    int offset,
    long total,
    int totalPages,
    boolean hasNext,
    boolean hasPrevious
) {
    public static PaginationMeta of(long total, PageRequest page) {
        int totalPages = (int) Math.ceil((double) total / page.limit());
        boolean hasNext = page.offset() + page.limit() < total;
        boolean hasPrevious = page.offset() > 0;
        return new PaginationMeta(
            page.limit(), page.offset(), total, totalPages, hasNext, hasPrevious
        );
    }
}

