import {useCallback} from 'react';
import type {PackageOption} from '@/lib/api/types.ts';
import {getMethodPackages} from '@/lib/api/methods.ts';
import {useAsyncResource} from '@/hooks/useAsyncResource.ts';

interface UseMethodPackagesOptions {
    workspaceId?: string;
    sessionId?: string;
}

export function useMethodPackages({workspaceId, sessionId}: UseMethodPackagesOptions) {
    const key = workspaceId && sessionId ? JSON.stringify([workspaceId, sessionId]) : null;
    const request = useCallback((signal: AbortSignal) => {
        if (!workspaceId || !sessionId) {
            return Promise.resolve<readonly PackageOption[]>([]);
        }
        return getMethodPackages(workspaceId, sessionId, signal);
    }, [workspaceId, sessionId]);

    const {status, data, error, load} = useAsyncResource<readonly PackageOption[]>({
        key,
        request,
        auto: false,
    });

    const packagesPendingOrLoaded = status === 'loading' || status === 'ready';
    const loadPackages = useCallback(() => {
        if (!workspaceId || !sessionId || packagesPendingOrLoaded) return;
        load();
    }, [workspaceId, sessionId, packagesPendingOrLoaded, load]);

    return {
        packages: data ?? [],
        packagesLoading: status === 'loading',
        packagesLoaded: status === 'ready',
        packagesError: status === 'error' ? error : null,
        loadPackages,
    };
}
