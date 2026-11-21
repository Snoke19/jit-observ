import {useCallback, useMemo} from 'react';

const PACKAGE_FILTER_PARAM = 'packageFilter';

function parsePackageTokens(value: string | null): string[] {
    return value ? value.split(',').map(token => token.trim()).filter(token => token !== '') : [];
}

type UsePackageFilterParamsOptions = {
    search: string;
    setSearchParams: (params: URLSearchParams) => void;
};

export function usePackageFilterParams({search, setSearchParams}: UsePackageFilterParamsOptions) {
    const tokens = useMemo(
        () => parsePackageTokens(new URLSearchParams(search).get(PACKAGE_FILTER_PARAM)),
        [search]
    );

    const setTokens = useCallback((nextTokens: string[]) => {
        const params = new URLSearchParams(search);
        if (nextTokens.length) {
            params.set(PACKAGE_FILTER_PARAM, nextTokens.join(','));
        } else {
            params.delete(PACKAGE_FILTER_PARAM);
        }
        setSearchParams(params);
    }, [search, setSearchParams]);

    const addToken = useCallback((rawToken: string) => {
        const token = rawToken.trim();
        if (!token || tokens.includes(token)) return;
        setTokens([...tokens, token]);
    }, [tokens, setTokens]);

    const removeToken = useCallback((token: string) => {
        setTokens(tokens.filter(current => current !== token));
    }, [tokens, setTokens]);

    const clearTokens = useCallback(() => {
        setTokens([]);
    }, [setTokens]);

    return {tokens, addToken, removeToken, clearTokens};
}