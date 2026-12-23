import {useCallback} from 'react';
import type {CompiledMethodsStatistics} from '@/lib/api/types.ts';
import {getMethodsStatistics} from '@/lib/api/methods.ts';
import {useAsyncResource} from '@/hooks/useAsyncResource.ts';

interface UseMethodsStatisticsOptions {
    workspaceId: string;
    sessionId: string;
    refreshSignal: number;
}

export function useMethodsStatistics({workspaceId, sessionId, refreshSignal}: UseMethodsStatisticsOptions) {
    const key = JSON.stringify([workspaceId, sessionId]);
    const request = useCallback(
        (signal: AbortSignal) => getMethodsStatistics(workspaceId, sessionId, signal),
        [workspaceId, sessionId],
    );

    const {status, data, error} = useAsyncResource<CompiledMethodsStatistics>({
        key,
        request,
        auto: true,
        revision: refreshSignal,
    });

    if (data !== undefined) {
        return {kind: 'ready', statistics: data} as const;
    }

    if (status === 'error') {
        return {kind: 'error', error} as const;
    }

    return {kind: 'initial'} as const;
}
