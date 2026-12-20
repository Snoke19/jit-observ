package com.observe.shared.pagination;

import java.util.List;

public record PageResult<T>(List<T> items, long total, PageRequest page) {

    public PageResult {
        items = List.copyOf(items);
        if (total < 0) {
            throw new IllegalArgumentException("total must not be negative: " + total);
        }
    }

    public static <T> PageResult<T> of(List<T> items, long total, PageRequest page) {
        return new PageResult<>(items, total, page);
    }

    public boolean hasNext() {
        return page.offset() + items.size() < total;
    }

    public boolean hasPrevious() {
        return page.offset() > 0;
    }

    public int totalPages() {
        return page.limit() == 0 ? 0 : (int) Math.ceil((double) total / page.limit());
    }
}