import {useLoaderData, useLocation, useNavigation, useParams, useRevalidator, useSearchParams} from 'react-router';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsSort} from './hooks/useMethodsSort.ts';
import {useMethodsFilterParams} from './hooks/useMethodsFilterParams.ts';
import {usePackageOptions} from './hooks/usePackageOptions.ts';
import {MethodsStats} from './components/MethodsStats.tsx';
import {MethodsTable} from './components/MethodsTable.tsx';
import {MethodsFilterInput} from './components/MethodsFilterInput.tsx';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const {workspaceId, sessionId} = useParams();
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

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compiled-methods analysis needs a completed session report."
                onRetry={() => revalidate.revalidate()}
            />
        );
    }

    if (packagesState.kind === 'error') {
        throw packagesState.error;
    }

    const packages = packagesState.kind === 'ready' ? packagesState.packages : [];

    return (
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
                            countTotal={data.report.packageFilteredMemberCount}
                        />
                    </div>
                    {data.report.packageFilteredMemberCount === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No compilation attempts were recorded for this session.
                        </div>
                    ) : data.report.methods.length === 0 ? (
                        <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                            No methods match the current search and filters.
                        </div>
                    ) : (
                        <MethodsTable methods={sortedMethods} sort={sort} onSortToggle={toggleSort}/>
                    )}
                </div>
            </TableCard>
        </div>
    );
}
