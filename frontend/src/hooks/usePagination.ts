import {useCallback, useMemo} from 'react';
import {useLocation, useNavigation, useSearchParams} from 'react-router';
import {
    offsetToPage,
    PAGE_SIZE_OPTIONS,
    PAGINATION_MAX_LIMIT,
    type PaginationMetaLike,
    withPage,
    withPageSize,
} from '@/lib/pagination.ts';

export type PaginationControls = {
    page: number;
    pageCount: number;
    pageSize: number;
    pageSizeOptions: readonly number[];
    offset: number;
    total: number;
    start: number;
    end: number;
    hasPrevious: boolean;
    hasNext: boolean;
    setPage: (page: number) => void;
    setLimit: (limit: number) => void;
};

const EMPTY_META: PaginationMetaLike = {limit: 0, offset: 0, total: 0, totalPages: 0};

export function usePagination(meta: PaginationMetaLike | null | undefined): PaginationControls {
    const effectiveMeta = meta ?? EMPTY_META;
    const {limit, offset, total, totalPages} = effectiveMeta;

    const [, setSearchParams] = useSearchParams();
    const location = useLocation();
    const navigation = useNavigation();
    const search = navigation.location?.search ?? location.search;

    const pageCount = Math.max(totalPages, 0);
    const lastPage = Math.max(pageCount - 1, 0);
    const page = Math.min(offsetToPage(offset, limit), lastPage);

    const start = total === 0 ? 0 : Math.min(offset + 1, total);
    const end = Math.min(offset + Math.max(limit, 0), total);
    const hasPrevious = page > 0;
    const hasNext = page < lastPage;

    const pageSizeOptions = useMemo(() => {
        const sizes = new Set<number>(PAGE_SIZE_OPTIONS);
        if (limit > 0) {
            sizes.add(limit);
        }
        return [...sizes].sort((a, b) => a - b);
    }, [limit]);

    const setPage = useCallback((nextPage: number) => {
        if (limit <= 0) {
            return;
        }
        const requested = Number.isFinite(nextPage) ? Math.trunc(nextPage) : page;
        const target = Math.min(Math.max(requested, 0), lastPage);
        if (target === page) {
            return;
        }
        setSearchParams(withPage(new URLSearchParams(search), target, limit));
    }, [lastPage, limit, page, search, setSearchParams]);

    const setLimit = useCallback((nextLimit: number) => {
        if (!Number.isFinite(nextLimit)) {
            return;
        }
        const clamped = Math.min(Math.max(Math.trunc(nextLimit), 1), PAGINATION_MAX_LIMIT);
        if (clamped === limit) {
            return;
        }
        setSearchParams(withPageSize(new URLSearchParams(search), clamped));
    }, [limit, search, setSearchParams]);

    return {
        page,
        pageCount,
        pageSize: limit,
        pageSizeOptions,
        offset,
        total,
        start,
        end,
        hasPrevious,
        hasNext,
        setPage,
        setLimit,
    };
}