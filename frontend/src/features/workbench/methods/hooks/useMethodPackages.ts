import {useCallback, useEffect, useRef, useState} from 'react';
import type {PackageOption} from '@/lib/api/types.ts';
import {getMethodPackages} from '@/lib/api/methods.ts';

interface UseMethodPackagesOptions {
    workspaceId?: string;
    sessionId?: string;
}

type PackagesState = {
    workspaceId: string;
    sessionId: string;
    status: 'loading' | 'ready' | 'error';
    packages: readonly PackageOption[];
    error?: unknown;
};

export function useMethodPackages({workspaceId, sessionId}: UseMethodPackagesOptions) {
    const [packagesState, setPackagesState] = useState<PackagesState | null>(null);
    const packagesController = useRef<AbortController | null>(null);

    useEffect(() => {
        return () => {
            packagesController.current?.abort();
            setPackagesState(prev => prev?.status === 'loading' ? null : prev);
        };
    }, [workspaceId, sessionId]);

    const currentPackages = packagesState !== null &&
    packagesState.workspaceId === workspaceId &&
    packagesState.sessionId === sessionId ? packagesState : null;

    const packages = currentPackages?.status === 'ready' ? currentPackages.packages : [];
    const packagesLoading = currentPackages?.status === 'loading';
    const packagesLoaded = currentPackages?.status === 'ready';
    const packagesError = currentPackages?.status === 'error' ? currentPackages.error : null;
    const packagesPendingOrLoaded = currentPackages?.status === 'loading' || currentPackages?.status === 'ready';

    const loadPackages = useCallback(() => {
        if (!workspaceId || !sessionId || packagesPendingOrLoaded) return;

        packagesController.current?.abort();
        const controller = new AbortController();
        packagesController.current = controller;
        setPackagesState({workspaceId, sessionId, status: 'loading', packages: []});

        getMethodPackages(workspaceId, sessionId, controller.signal)
            .then(result => {
                if (controller.signal.aborted) return;
                setPackagesState({workspaceId, sessionId, status: 'ready', packages: result});
            })
            .catch((error: unknown) => {
                if (controller.signal.aborted) return;
                setPackagesState({workspaceId, sessionId, status: 'error', packages: [], error});
            });
    }, [workspaceId, sessionId, packagesPendingOrLoaded]);

    return {packages, packagesLoading, packagesLoaded, packagesError, loadPackages};
}
