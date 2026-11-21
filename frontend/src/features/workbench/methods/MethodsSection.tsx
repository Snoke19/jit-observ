import {useCallback, useMemo} from 'react';
import {useLoaderData, useLocation, useNavigation, useRevalidator, useSearchParams} from 'react-router';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsQuery} from './hooks/useMethodsQuery.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsToolbar} from './components/MethodsToolbar.tsx';
import {PackageTokenInput} from './components/PackageTokenInput.tsx';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';

const PACKAGE_FILTER_PARAM = 'packageFilter';

function parsePackageTokens(value: string | null): string[] {
    return value ? value.split(',').map(token => token.trim()).filter(token => token !== '') : [];
}

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const revalidate = useRevalidator();
    const [, setSearchParams] = useSearchParams();
    const location = useLocation();
    const navigation = useNavigation();
    const methods = data.kind === 'report' ? data.report.methods : [];
    const {query, setQuery, sort, toggleSort, visibleMethods} = useMethodsQuery(methods);

    // The URL updates only after the loader resolves; read the pending location
    // so a chosen package shows in the input while its fetch is still running.
    const search = navigation.location?.search ?? location.search;
    const packageTokens = useMemo(
        () => parsePackageTokens(new URLSearchParams(search).get(PACKAGE_FILTER_PARAM)),
        [search]
    );

    const updatePackageFilter = useCallback((tokens: string[]) => {
        const params = new URLSearchParams(search);
        if (tokens.length) {
            params.set(PACKAGE_FILTER_PARAM, tokens.join(','));
        } else {
            params.delete(PACKAGE_FILTER_PARAM);
        }
        setSearchParams(params);
    }, [search, setSearchParams]);

    const addPackageToken = useCallback((rawToken: string) => {
        const token = rawToken.trim();
        if (!token || packageTokens.includes(token)) return;
        updatePackageFilter([...packageTokens, token]);
    }, [packageTokens, updatePackageFilter]);

    const removePackageToken = useCallback((token: string) => {
        updatePackageFilter(packageTokens.filter(current => current !== token));
    }, [packageTokens, updatePackageFilter]);

    const clearPackageTokens = useCallback(() => {
        updatePackageFilter([]);
    }, [updatePackageFilter]);

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compiled-methods analysis needs a completed session report."
                onRetry={() => revalidate.revalidate()}
            />
        );
    }

    return (
        <div className="flex flex-col gap-4">
            <MethodsStats report={data.report}/>
            <TableCard className="w-full">
                <div className="min-w-0">
                    <MethodsToolbar
                        query={query}
                        onQueryChange={setQuery}
                        countVisible={visibleMethods.length}
                        countTotal={data.report.compiledMemberCount}
                    >
                        <PackageTokenInput
                            packages={data.packages}
                            selected={packageTokens}
                            onSelect={addPackageToken}
                            onRemove={removePackageToken}
                            onClear={clearPackageTokens}
                        />
                    </MethodsToolbar>
                    {data.report.compiledMemberCount === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No compilation attempts were recorded for this session.
                        </div>
                    ) : visibleMethods.length === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No methods match the current search and filters.
                        </div>
                    ) : (
                        <MethodsTable methods={visibleMethods} sort={sort} onSortToggle={toggleSort}/>
                    )}
                </div>
            </TableCard>
        </div>
    );
}
