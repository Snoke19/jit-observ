import {useCallback, useMemo} from 'react';
import {withoutPage} from '@/lib/pagination.ts';

const PACKAGE_FILTER_PARAM = 'packageFilter';
const SEARCH_PARAM = 'search';

export function parsePackageTokens(value: string | readonly string[] | null | undefined): string[] {
    if (!value) return [];

    const rawTokens = typeof value === 'string' ? value.split(',') : value.flatMap(v => v.split(','));
    const seen = new Set<string>();
    const tokens: string[] = [];

    for (const raw of rawTokens) {
        const trimmed = raw.trim();
        if (trimmed !== '' && !seen.has(trimmed)) {
            seen.add(trimmed);
            tokens.push(trimmed);
        }
    }
    return tokens;
}

type UseMethodsFilterParamsOptions = {
    search: string;
    setSearchParams: (params: URLSearchParams) => void;
};

export function useMethodsFilterParams({search, setSearchParams}: UseMethodsFilterParamsOptions) {
    const {tokens, query} = useMemo(() => {
        const params = new URLSearchParams(search);

        return {
            tokens: parsePackageTokens(params.getAll(PACKAGE_FILTER_PARAM)),
            query: params.get(SEARCH_PARAM) ?? '',
        };
    }, [search]);

    const update = useCallback((mutate: (params: URLSearchParams) => void) => {
        const params = withoutPage(new URLSearchParams(search));
        mutate(params);
        setSearchParams(params);
    }, [search, setSearchParams]);

    const setQuery = useCallback((word: string) => {
        update(params => {
            if (word) {
                params.set(SEARCH_PARAM, word);
            } else {
                params.delete(SEARCH_PARAM);
            }
        });
    }, [update]);

    const addToken = useCallback((rawToken: string) => {
        const token = rawToken.trim();
        if (!token || tokens.includes(token)) {
            return;
        }

        update(params => {
            setPackageTokens(params, [...tokens, token]);
            params.delete(SEARCH_PARAM);
        });
    }, [tokens, update]);

    const removeToken = useCallback((token: string) => {
        update(params => setPackageTokens(params, tokens.filter(current => current !== token)));
    }, [tokens, update]);

    const clearAll = useCallback(() => {
        update(params => {
            params.delete(PACKAGE_FILTER_PARAM);
            params.delete(SEARCH_PARAM);
        });
    }, [update]);

    return {tokens, query, setQuery, addToken, removeToken, clearAll};
}

function setPackageTokens(params: URLSearchParams, tokens: string[]): void {
    params.delete(PACKAGE_FILTER_PARAM);
    if (tokens.length) {
        params.set(PACKAGE_FILTER_PARAM, tokens.join(','));
    }
}