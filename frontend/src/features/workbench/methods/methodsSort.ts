import {withoutPage} from '@/lib/pagination.ts';
import {COMPILED_METHOD_SORT_KEYS, type CompiledMethodSortKey, type SortDirection,} from '@/lib/api/methods.ts';

export const METHODS_SORT_PARAMS = {
    sort: 'sort',
    direction: 'direction',
} as const;

export const DEFAULT_SORT_DIRECTIONS: Record<CompiledMethodSortKey, SortDirection> = {
    compileId: 'asc',
    method: 'asc',
    compiler: 'asc',
    level: 'desc',
    iicount: 'desc',
    compiles: 'desc',
    nativeSize: 'desc',
    queued: 'asc',
    compileStart: 'desc',
    nmethodEmit: 'desc',
};

export type MethodsSort = {
    key: CompiledMethodSortKey;
    direction: SortDirection;
};

function isSortKey(value: string): value is CompiledMethodSortKey {
    return (COMPILED_METHOD_SORT_KEYS as readonly string[]).includes(value);
}

/**
 * Parses `sort` / `direction` from the URL. Unknown sort keys disable sorting;
 * missing or unknown directions fall back to ascending to match the backend.
 */
export function parseMethodsSort(searchParams: URLSearchParams): MethodsSort | null {
    const rawKey = searchParams.get(METHODS_SORT_PARAMS.sort)?.trim();
    if (!rawKey || !isSortKey(rawKey)) {
        return null;
    }

    const rawDirection = searchParams.get(METHODS_SORT_PARAMS.direction)?.trim().toLowerCase();
    return {
        key: rawKey,
        direction: rawDirection === 'desc' ? 'desc' : 'asc',
    };
}

export function nextMethodsSort(current: MethodsSort | null, key: CompiledMethodSortKey): MethodsSort {
    if (current?.key === key) {
        return {key, direction: current.direction === 'asc' ? 'desc' : 'asc'};
    }
    return {key, direction: DEFAULT_SORT_DIRECTIONS[key]};
}

/**
 * Returns URL search params sorted by `key`, keeping filters and page size
 * while returning to the first page.
 */
export function toggleMethodsSort(
    searchParams: URLSearchParams,
    current: MethodsSort | null,
    key: CompiledMethodSortKey,
): URLSearchParams {
    const sort = nextMethodsSort(current, key);
    const next = withoutPage(new URLSearchParams(searchParams));
    next.set(METHODS_SORT_PARAMS.sort, sort.key);
    next.set(METHODS_SORT_PARAMS.direction, sort.direction);
    return next;
}
