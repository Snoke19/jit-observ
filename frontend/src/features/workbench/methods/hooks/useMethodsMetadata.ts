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

export function useMethodsMetadata({workspaceId, sessionId, refreshSignal}: UseMethodsMetadataOptions) {
    const [state, setState] = useState<MethodsMetadataState>({kind: 'initial'});

    useEffect(() => {
        const controller = new AbortController();

        getMethodsStatistics(workspaceId, sessionId, controller.signal)
            .then(statistics => {
                if (controller.signal.aborted) return;
                setState({kind: 'ready', statistics});
            })
            .catch((error: unknown) => {
                if (controller.signal.aborted) return;

                setState(prev => prev.kind === 'ready' ? prev : {kind: 'error', error});
            });

        return () => controller.abort();
    }, [workspaceId, sessionId, refreshSignal]);

    return state;
}
