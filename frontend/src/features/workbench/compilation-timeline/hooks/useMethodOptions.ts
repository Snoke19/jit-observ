import {useCallback, useEffect, useRef, useState} from 'react';
import {getMethodOptions} from '@/lib/api/methods.ts';
import type {MethodOption} from '@/lib/api/types.ts';

export const METHOD_OPTIONS_PAGE_SIZE = 20;
export const METHOD_OPTIONS_SEARCH_DEBOUNCE_MS = 250;

export type MethodOptionsState =
    | { kind: 'idle' }
    | { kind: 'loading' }
    | {
    kind: 'ready';
    options: MethodOption[];
    total: number;
    hasNext: boolean;
    loadingMore: boolean;
    loadMoreError: unknown | null;
}
    | { kind: 'error'; error: unknown };

type MethodOptionsResult = {
    key: string;
    state: MethodOptionsState;
};

type ActiveQuery = {
    key: string;
    workspaceId: string;
    sessionId: string;
    search: string;
    controller: AbortController;
    nextOffset: number;
    hasNext: boolean;
    loadingMore: boolean;
    active: boolean;
};

export type MethodOptions = {
    state: MethodOptionsState;
    search: string;
    setSearch: (search: string) => void;
    loadMore: () => void;
};

export function useMethodOptions(workspaceId: string, sessionId: string, enabled: boolean): MethodOptions {
    const requestKey = `${workspaceId}\u0000${sessionId}`;
    const [searchState, setSearchState] = useState({requestKey, value: ''});
    const search = searchState.requestKey === requestKey ? searchState.value : '';
    const normalizedSearch = search.trim();
    const queryKey = `${requestKey}\u0000${normalizedSearch}`;

    const [result, setResult] = useState<MethodOptionsResult | null>(null);
    const activeQueryRef = useRef<ActiveQuery | null>(null);

    const setSearch = useCallback((value: string) => {
        setSearchState(prev => prev.requestKey === requestKey && prev.value === value
            ? prev
            : {requestKey, value});
    }, [requestKey]);

    useEffect(() => {
        if (!enabled) return;

        const controller = new AbortController();
        const query: ActiveQuery = {
            key: queryKey,
            workspaceId,
            sessionId,
            search: normalizedSearch,
            controller,
            nextOffset: 0,
            hasNext: false,
            loadingMore: false,
            active: true,
        };
        activeQueryRef.current = query;

        const loadFirstPage = () => {
            setResult({key: queryKey, state: {kind: 'loading'}});
            getMethodOptions(
                workspaceId,
                sessionId,
                controller.signal,
                normalizedSearch || undefined,
                METHOD_OPTIONS_PAGE_SIZE,
                0,
            )
                .then(page => {
                    if (!query.active) return;
                    query.nextOffset = page.pagination.offset + page.pagination.limit;
                    query.hasNext = page.pagination.hasNext;
                    setResult({
                        key: queryKey,
                        state: {
                            kind: 'ready',
                            options: page.data,
                            total: page.pagination.total,
                            hasNext: page.pagination.hasNext,
                            loadingMore: false,
                            loadMoreError: null,
                        },
                    });
                })
                .catch(error => {
                    if (!query.active) return;
                    setResult({key: queryKey, state: {kind: 'error', error}});
                });
        };

        let timer: ReturnType<typeof setTimeout> | undefined;
        if (normalizedSearch) {
            timer = setTimeout(loadFirstPage, METHOD_OPTIONS_SEARCH_DEBOUNCE_MS);
        } else {
            loadFirstPage();
        }

        return () => {
            query.active = false;
            controller.abort();
            if (timer !== undefined) clearTimeout(timer);
            if (activeQueryRef.current === query) activeQueryRef.current = null;
        };
    }, [enabled, normalizedSearch, queryKey, sessionId, workspaceId]);

    const loadMore = useCallback(() => {
        const query = activeQueryRef.current;
        if (!query || !query.active || !query.hasNext || query.loadingMore) return;

        query.loadingMore = true;
        setResult(prev => prev?.key === query.key && prev.state.kind === 'ready'
            ? {
                key: prev.key,
                state: {
                    ...prev.state,
                    loadingMore: true,
                    loadMoreError: null,
                },
            }
            : prev);

        getMethodOptions(
            query.workspaceId,
            query.sessionId,
            query.controller.signal,
            query.search || undefined,
            METHOD_OPTIONS_PAGE_SIZE,
            query.nextOffset,
        )
            .then(page => {
                if (!query.active) return;
                query.loadingMore = false;
                query.nextOffset = page.pagination.offset + page.pagination.limit;
                query.hasNext = page.pagination.hasNext;
                setResult(prev => prev?.key === query.key && prev.state.kind === 'ready'
                    ? {
                        key: prev.key,
                        state: {
                            ...prev.state,
                            options: [...prev.state.options, ...page.data],
                            total: page.pagination.total,
                            hasNext: page.pagination.hasNext,
                            loadingMore: false,
                            loadMoreError: null,
                        },
                    }
                    : prev);
            })
            .catch(error => {
                if (!query.active) return;
                query.loadingMore = false;
                setResult(prev => prev?.key === query.key && prev.state.kind === 'ready'
                    ? {
                        key: prev.key,
                        state: {
                            ...prev.state,
                            loadingMore: false,
                            loadMoreError: error,
                        },
                    }
                    : prev);
            });
    }, []);

    const state: MethodOptionsState = !enabled
        ? {kind: 'idle'}
        : result?.key === queryKey
            ? result.state
            : {kind: 'loading'};

    return {state, search, setSearch, loadMore};
}
