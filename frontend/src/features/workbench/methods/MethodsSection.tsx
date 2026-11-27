import {
    Outlet,
    useLocation,
    useNavigation,
    useParams,
    useRevalidator,
    useRouteLoaderData,
    useSearchParams
} from 'react-router';
import {METHODS_ROUTE_ID, type MethodsLoaderData} from './methodsLoader.ts';
import {useMethodsSort} from './hooks/useMethodsSort.ts';
import {useMethodsFilterParams} from './hooks/useMethodsFilterParams.ts';
import {usePackageOptions} from './hooks/usePackageOptions.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsFilterInput} from './components/MethodsFilterInput.tsx';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';

export default function MethodsSection() {
    const data = useRouteLoaderData(METHODS_ROUTE_ID) as MethodsLoaderData;
    const {workspaceId, sessionId, methodId} = useParams();
    if (!workspaceId || !sessionId) throw new Error('MethodsSection rendered outside its route: workspaceId and sessionId are required');
    const revalidate = useRevalidator();
    const [, setSearchParams] = useSearchParams();
    const location = useLocation();
    const navigation = useNavigation();
    const methods = data.kind === 'report' ? data.report.methods : [];
    const {sort, toggleSort, sortedMethods} = useMethodsSort(methods);

    const search = navigation.location?.search ?? location.search;
    const {
        tokens: packageTokens,
        query,
        setQuery,
        addToken: addPackageToken,
        removeToken: removePackageToken,
        clearAll: clearFilters,
    } = useMethodsFilterParams({search, setSearchParams});

    const packagesState = usePackageOptions(workspaceId, sessionId, data.kind === 'report');

    if (packagesState.kind === 'error') {
        throw packagesState.error;
    }

    const packages = packagesState.kind === 'ready' ? packagesState.packages : [];
    const hasActiveFilters = packageTokens.length > 0 || query.trim() !== '';

    return (
        <>
            <div hidden={Boolean(methodId)}>
                {data.kind === 'unavailable' ? (
                    <ReportUnavailableNotice
                        message="The compiled-methods analysis needs a completed session report."
                        onRetry={() => revalidate.revalidate()}
                    />
                ) : (
                    <div className="flex flex-col gap-4">
                        <MethodsStats report={data.report}/>
                        <TableCard className="w-full">
                            <div className="min-w-0">
                                <div className="flex items-center bg-muted/50 px-3 py-3">
                                    <MethodsFilterInput
                                        appliedQuery={query}
                                        onApplyQuery={setQuery}
                                        packages={packages}
                                        packagesLoading={packagesState.kind === 'loading' || packagesState.kind === 'disabled'}
                                        selected={packageTokens}
                                        onSelect={addPackageToken}
                                        onRemove={removePackageToken}
                                        onClear={clearFilters}
                                        countVisible={data.report.methods.length}
                                    />
                                </div>
                                {data.report.methods.length === 0 ? (
                                    <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                                        {data.report.compilationCount === 0 && !hasActiveFilters
                                            ? 'No compilation attempts were recorded for this session.'
                                            : 'No methods match the current search and filters.'}
                                    </div>
                                ) : (
                                    <MethodsTable
                                        methods={sortedMethods}
                                        sort={sort}
                                        onSortToggle={toggleSort}
                                        methodDestination={method => `${location.pathname}/${method.methodId}${location.search}`}
                                    />
                                )}
                            </div>
                        </TableCard>
                    </div>
                )}
            </div>
            <Outlet/>
        </>
    );
}
