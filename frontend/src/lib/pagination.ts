export const PAGINATION_DEFAULT_LIMIT = 10;
export const PAGINATION_MAX_LIMIT = 500;
export const PAGE_SIZE_OPTIONS = [10, 20, 50] as const;

export const PAGINATION_QUERY_PARAMS = {
    limit: 'limit',
    offset: 'offset',
} as const;

export type PageRequest = {
    limit: number;
    offset: number;
};

export type PaginationMetaLike = {
    limit: number;
    offset: number;
    total: number;
    totalPages: number;
};

function parseIntegerParam(value: string | null): number | undefined {
    if (value === null || value.trim() === '') {
        return undefined;
    }
    const parsed = Number(value);
    return Number.isInteger(parsed) ? parsed : undefined;
}

/**
 * Parses `limit` / `offset` from a URLSearchParams into a valid, page-aligned
 * request. Invalid values fall back to defaults/clamps instead of reaching the
 * backend, and offset is normalized to a multiple of limit so that every page
 * starts exactly where the previous one ended.
 */
export function parsePageRequest(searchParams: URLSearchParams): PageRequest {
    const rawLimit = parseIntegerParam(searchParams.get(PAGINATION_QUERY_PARAMS.limit));
    const limit = rawLimit === undefined
        ? PAGINATION_DEFAULT_LIMIT
        : Math.min(Math.max(rawLimit, 1), PAGINATION_MAX_LIMIT);

    const rawOffset = parseIntegerParam(searchParams.get(PAGINATION_QUERY_PARAMS.offset));
    const requestedOffset = rawOffset === undefined ? 0 : Math.max(rawOffset, 0);
    const offset = Math.floor(requestedOffset / limit) * limit;

    return {limit, offset};
}

export function pageToOffset(page: number, limit: number): number {
    return Math.max(0, Math.floor(page)) * limit;
}

export function offsetToPage(offset: number, limit: number): number {
    if (limit <= 0) {
        return 0;
    }
    return Math.floor(Math.max(0, offset) / limit);
}

/**
 * Returns a copy of the search params positioned at `page` (0-based).
 * `limit` is always written so the page size is pinned and deterministic.
 */
export function withPage(searchParams: URLSearchParams, page: number, limit: number): URLSearchParams {
    const next = new URLSearchParams(searchParams);
    next.set(PAGINATION_QUERY_PARAMS.limit, String(limit));

    const offset = pageToOffset(page, limit);
    if (offset > 0) {
        next.set(PAGINATION_QUERY_PARAMS.offset, String(offset));
    } else {
        next.delete(PAGINATION_QUERY_PARAMS.offset);
    }

    return next;
}

/**
 * Returns a copy of the search params with pagination reset to the first page.
 * Use this whenever filters/search change.
 */
export function withoutPage(searchParams: URLSearchParams): URLSearchParams {
    const next = new URLSearchParams(searchParams);
    next.delete(PAGINATION_QUERY_PARAMS.offset);
    return next;
}

export function withPageSize(searchParams: URLSearchParams, limit: number): URLSearchParams {
    const next = new URLSearchParams(searchParams);
    next.set(PAGINATION_QUERY_PARAMS.limit, String(limit));
    next.delete(PAGINATION_QUERY_PARAMS.offset);
    return next;
}