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

    const setQuery = useCallback((word: string) => {
        const params = withoutPage(new URLSearchParams(search));
        if (word) {
            params.set(SEARCH_PARAM, word);
        } else {
            params.delete(SEARCH_PARAM);
        }

        setSearchParams(params);
    }, [search, setSearchParams]);

    const addToken = useCallback((rawToken: string) => {
        const token = rawToken.trim();
        if (!token) {
            return;
        }

        const params = withoutPage(new URLSearchParams(search));
        const nextTokens = parsePackageTokens(params.getAll(PACKAGE_FILTER_PARAM));
        if (nextTokens.includes(token)) {
            return;
        }

        params.delete(PACKAGE_FILTER_PARAM);
        params.set(PACKAGE_FILTER_PARAM, [...nextTokens, token].join(','));
        params.delete(SEARCH_PARAM);

        setSearchParams(params);
    }, [search, setSearchParams]);

    const removeToken = useCallback((token: string) => {
        const params = withoutPage(new URLSearchParams(search));
        const nextTokens = parsePackageTokens(params.getAll(PACKAGE_FILTER_PARAM)).filter(current => current !== token);

        params.delete(PACKAGE_FILTER_PARAM);
        if (nextTokens.length) {
            params.set(PACKAGE_FILTER_PARAM, nextTokens.join(','));
        }

        setSearchParams(params);
    }, [search, setSearchParams]);

    const clearAll = useCallback(() => {
        const params = withoutPage(new URLSearchParams(search));
        params.delete(PACKAGE_FILTER_PARAM);
        params.delete(SEARCH_PARAM);

        setSearchParams(params);
    }, [search, setSearchParams]);

    return {tokens, query, setQuery, addToken, removeToken, clearAll};
}
