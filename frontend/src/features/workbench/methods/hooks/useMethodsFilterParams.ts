import {useCallback, useMemo} from 'react';

const PACKAGE_FILTER_PARAM = 'packageFilter';
const SEARCH_PARAM = 'search';

function parsePackageTokens(value: string | null): string[] {
    return value ? value.split(',').map(token => token.trim()).filter(token => token !== '') : [];
}

type UseMethodsFilterParamsOptions = {
    search: string;
    setSearchParams: (params: URLSearchParams) => void;
};

export function useMethodsFilterParams({search, setSearchParams}: UseMethodsFilterParamsOptions) {
    const {tokens, query} = useMemo(() => {
        const params = new URLSearchParams(search);

        return {
            tokens: parsePackageTokens(params.get(PACKAGE_FILTER_PARAM)),
            query: params.get(SEARCH_PARAM) ?? '',
        };
    }, [search]);

    const setQuery = useCallback((word: string) => {
        const params = new URLSearchParams(search);
        if (word) {
            params.set(SEARCH_PARAM, word);
        } else {
            params.delete(SEARCH_PARAM);
        }

        setSearchParams(params);
    }, [search, setSearchParams]);

    const addToken = useCallback((rawToken: string) => {
        const token = rawToken.trim();
        if (!token) return;

        const params = new URLSearchParams(search);
        const nextTokens = parsePackageTokens(params.get(PACKAGE_FILTER_PARAM));
        if (nextTokens.includes(token)) return;

        params.set(PACKAGE_FILTER_PARAM, [...nextTokens, token].join(','));
        params.delete(SEARCH_PARAM);

        setSearchParams(params);
    }, [search, setSearchParams]);

    const removeToken = useCallback((token: string) => {
        const params = new URLSearchParams(search);
        const nextTokens = parsePackageTokens(params.get(PACKAGE_FILTER_PARAM)).filter(current => current !== token);

        if (nextTokens.length) {
            params.set(PACKAGE_FILTER_PARAM, nextTokens.join(','));
        } else {
            params.delete(PACKAGE_FILTER_PARAM);
        }

        setSearchParams(params);
    }, [search, setSearchParams]);

    const clearAll = useCallback(() => {
        const params = new URLSearchParams(search);
        params.delete(PACKAGE_FILTER_PARAM);
        params.delete(SEARCH_PARAM);

        setSearchParams(params);
    }, [search, setSearchParams]);

    return {tokens, query, setQuery, addToken, removeToken, clearAll};
}
