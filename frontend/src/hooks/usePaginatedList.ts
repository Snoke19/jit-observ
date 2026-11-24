import {useCallback, useMemo, useState} from 'react';

export function usePaginatedList<T>(items: readonly T[], pageSize: number) {
    const [pagination, setPagination] = useState({items, page: 0});

    const safePageSize = Math.max(1, pageSize);
    const pageCount = Math.max(1, Math.ceil(items.length / safePageSize));
    const page = pagination.items === items ? Math.max(0, Math.min(pagination.page, pageCount - 1)) : 0;
    const start = page * safePageSize;
    const visible = useMemo(() => items.slice(start, start + safePageSize), [items, start, safePageSize]);

    const setPage = useCallback((newPage: number | ((prevPage: number) => number)) => {
        setPagination(previous => {
            const current = previous.items === items ? Math.max(0, Math.min(previous.page, pageCount - 1)) : 0;
            const nextPage = typeof newPage === 'function' ? newPage(current) : newPage;
            return {items, page: nextPage};
        });
    }, [items, pageCount]);

    return {page, pageCount, start, visible, setPage};
}
