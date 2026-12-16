import {useEffect, useState} from 'react';
import {getMethodOptions} from '@/lib/api/methods.ts';
import type {MethodOption} from '@/lib/api/types.ts';

export type MethodOptionsState =
    | { kind: 'idle' }
    | { kind: 'loading' }
    | { kind: 'ready'; options: MethodOption[] }
    | { kind: 'error'; error: unknown };

type MethodOptionsResult = {
    requestKey: string;
    state: MethodOptionsState;
};

export function useMethodOptions(workspaceId: string, sessionId: string, enabled: boolean): MethodOptionsState {
    const requestKey = `${workspaceId}\u0000${sessionId}`;
    const [result, setResult] = useState<MethodOptionsResult | null>(null);

    useEffect(() => {
        if (!enabled) return;

        let active = true;
        const controller = new AbortController();

        getMethodOptions(workspaceId, sessionId, controller.signal)
            .then(options => {
                if (active) setResult({requestKey, state: {kind: 'ready', options}});
            })
            .catch(error => {
                if (active) setResult({requestKey, state: {kind: 'error', error}});
            });

        return () => {
            active = false;
            controller.abort();
        };
    }, [enabled, requestKey, workspaceId, sessionId]);

    return result?.requestKey === requestKey ? result.state : {kind: enabled ? 'loading' : 'idle'};
}
