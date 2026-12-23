import {useEffect, useState} from 'react';
import type {CompiledMethodsStatistics} from '@/lib/api/types.ts';
import {getMethodsStatistics} from '@/lib/api/methods.ts';

export type MethodsMetadataState =
    | { kind: 'initial' }
    | { kind: 'ready'; statistics: CompiledMethodsStatistics }
    | { kind: 'error'; error: unknown };

interface UseMethodsMetadataOptions {
    workspaceId: string;
    sessionId: string;
    refreshSignal: number;
}

type MetadataEntry =
    | { kind: 'ready'; workspaceId: string; sessionId: string; statistics: CompiledMethodsStatistics }
    | { kind: 'error'; workspaceId: string; sessionId: string; error: unknown };

export function useMethodsMetadata({workspaceId, sessionId, refreshSignal}: UseMethodsMetadataOptions) {
    const [entry, setEntry] = useState<MetadataEntry | null>(null);

    useEffect(() => {
        const controller = new AbortController();

        getMethodsStatistics(workspaceId, sessionId, controller.signal)
            .then(statistics => {
                if (controller.signal.aborted) return;
                setEntry({kind: 'ready', workspaceId, sessionId, statistics});
            })
            .catch((error: unknown) => {
                if (controller.signal.aborted) return;

                setEntry(prev => {
                    if (prev !== null && prev.kind === 'ready' &&
                        prev.workspaceId === workspaceId && prev.sessionId === sessionId) {
                        return prev;
                    }
                    return {kind: 'error', workspaceId, sessionId, error};
                });
            });

        return () => controller.abort();
    }, [workspaceId, sessionId, refreshSignal]);

    if (entry === null || entry.workspaceId !== workspaceId || entry.sessionId !== sessionId) {
        return {kind: 'initial'} as const;
    }

    if (entry.kind === 'error') {
        return {kind: 'error', error: entry.error} as const;
    }

    return {kind: 'ready', statistics: entry.statistics} as const;
}
