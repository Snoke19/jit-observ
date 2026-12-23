package com.observe.shared.pagination;

public record PagedResponse<T>(T data, PaginationMeta pagination) {
    public static <T> PagedResponse<T> of(T data, long total, PageRequest page) {
        return new PagedResponse<>(data, PaginationMeta.of(total, page));
    }
}
