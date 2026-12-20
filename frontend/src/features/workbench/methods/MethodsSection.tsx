import {useEffect, useRef, useState} from 'react';
import {
    useLoaderData,
    useLocation,
    useNavigation,
    useOutlet,
    useParams,
    useRevalidator,
    useSearchParams
} from 'react-router';
import {ApiError} from '@/lib/api/client.ts';
import type {CompiledMethodsStatistics, PackageOption} from '@/lib/api/types.ts';
import {getMethodPackages, getMethodsStatistics} from '@/lib/api/methods.ts';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {methodsLoader} from './methodsLoader.ts';
import {useMethodsFilterParams} from './hooks/useMethodsFilterParams.ts';
import {MethodsView} from './components/MethodsView.tsx';
import {usePagination} from "@/hooks/usePagination.ts";

type MethodsMetadataState =
    | { kind: 'loading'; key: string }
    | { kind: 'ready'; key: string; statistics: CompiledMethodsStatistics; packages: PackageOption[] }
    | { kind: 'unavailable'; key: string }
    | { kind: 'error'; key: string; error: unknown };

export default function MethodsSection() {
    const data = useLoaderData<typeof methodsLoader>();
    const {workspaceId, sessionId} = useParams();
    if (!workspaceId || !sessionId) {
        throw new Error('MethodsSection rendered outside its route: workspaceId and sessionId are required');
    }

    const revalidator = useRevalidator();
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

    // Statistics and package options are session-level data. They do not change
    // when only limit/offset changes, so keep them out of the pagination loader.
    // Search/filter changes and explicit router revalidation still fetch fresh data.
    const metadataParams = new URLSearchParams(search);
    metadataParams.delete('limit');
    metadataParams.delete('offset');
    const metadataKey = `${workspaceId}:${sessionId}?${metadataParams.toString()}`;
    const [retryCount, setRetryCount] = useState(0);
    const [refreshVersion, setRefreshVersion] = useState(0);
    const sameUrlNavigation =
        navigation.state === 'loading' &&
        navigation.location?.pathname === location.pathname &&
        navigation.location?.search === location.search &&
        navigation.location?.hash === location.hash;
    const refreshInProgress = revalidator.state === 'loading' || sameUrlNavigation;
    const previousRefreshInProgress = useRef(refreshInProgress);
    const [metadataState, setMetadataState] = useState<MethodsMetadataState>({
        kind: 'loading',
        key: metadataKey,
    });

    // Track explicit revalidation and same-URL navigations separately. Pagination
    // changes the query string and must not refresh session-level metadata.
    useEffect(() => {
        if (refreshInProgress && !previousRefreshInProgress.current) {
            setRefreshVersion(version => version + 1);
        }
        previousRefreshInProgress.current = refreshInProgress;
    }, [refreshInProgress]);

    useEffect(() => {
        if (data.kind !== 'report') return;

        const controller = new AbortController();
        let active = true;
        setMetadataState({kind: 'loading', key: metadataKey});

        Promise.all([
            getMethodsStatistics(workspaceId, sessionId, controller.signal),
            getMethodPackages(workspaceId, sessionId, controller.signal),
        ]).then(([statistics, packages]) => {
            if (active) {
                setMetadataState({kind: 'ready', key: metadataKey, statistics, packages});
            }
        }).catch((error: unknown) => {
            if (!active || controller.signal.aborted) return;
            if (error instanceof ApiError && error.code === 'REPORT_READ_FAILED') {
                setMetadataState({kind: 'unavailable', key: metadataKey});
                return;
            }
            setMetadataState({kind: 'error', key: metadataKey, error});
        });

        return () => {
            active = false;
            controller.abort();
        };
    }, [data.kind, metadataKey, refreshVersion, retryCount, sessionId, workspaceId]);

    if (outlet) return outlet;

    if (data.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compiled-methods analysis needs a completed session report."
                onRetry={() => revalidator.revalidate()}
            />
        );
    }

    if (metadataState.key !== metadataKey || metadataState.kind === 'loading') {
        return <div role="status" className="p-6 text-sm text-muted-foreground">Loading methods...</div>;
    }

    if (metadataState.kind === 'unavailable') {
        return (
            <ReportUnavailableNotice
                message="The compiled-methods analysis needs a completed session report."
                onRetry={() => setRetryCount(count => count + 1)}
            />
        );
    }

    if (metadataState.kind === 'error') {
        throw metadataState.error;
    }

    return (
        <MethodsView
            report={data.report}
            pagination={pagination}
            statistics={metadataState.statistics}
            packages={metadataState.packages}
            query={query}
            packageTokens={packageTokens}
            onApplyQuery={setQuery}
            onSelectPackage={addPackageToken}
            onRemovePackage={removePackageToken}
            onClearFilters={clearFilters}
        />
    );
}
