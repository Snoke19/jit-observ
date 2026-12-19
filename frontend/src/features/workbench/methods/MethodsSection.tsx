import {
    useLoaderData,
    useLocation,
    useNavigation,
    useOutlet,
    useParams,
    useRevalidator,
    useSearchParams
} from 'react-router';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsFilterParams} from './hooks/useMethodsFilterParams.ts';
import {usePackageOptions} from './hooks/usePackageOptions.ts';
import {MethodsView} from './components/MethodsView.tsx';
import {usePagination} from "@/hooks/usePagination.ts";

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const {workspaceId, sessionId, methodId} = useParams();
    if (!workspaceId || !sessionId) {
        throw new Error('MethodsSection rendered outside its route: workspaceId and sessionId are required');
    }

    const revalidate = useRevalidator();
    const [, setSearchParams] = useSearchParams();
    const location = useLocation();
    const navigation = useNavigation();
    const outlet = useOutlet();

    const search = navigation.location?.search ?? location.search;
    const pagination = usePagination(data.kind === 'report' ? data.pagination : null);
    const {
        tokens: packageTokens,
        query,
        setQuery,
        addToken: addPackageToken,
        removeToken: removePackageToken,
        clearAll: clearFilters,
    } = useMethodsFilterParams({search, setSearchParams});

    const packagesState = usePackageOptions(workspaceId, sessionId, data.kind === 'report' && !methodId);

    if (outlet) return outlet;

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
        <MethodsView
            report={data.report}
            pagination={pagination}
            statistics={data.statistics}
            packages={packages}
            packagesLoading={packagesState.kind === 'loading' || packagesState.kind === 'disabled'}
            query={query}
            packageTokens={packageTokens}
            onApplyQuery={setQuery}
            onSelectPackage={addPackageToken}
            onRemovePackage={removePackageToken}
            onClearFilters={clearFilters}
        />
    );
}