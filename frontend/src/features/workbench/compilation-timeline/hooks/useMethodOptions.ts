import {useEffect, useState} from 'react';
import {getMethodOptions} from '@/lib/api/methods.ts';
import type {MethodOption} from '@/lib/api/types.ts';

export type MethodOptionsState =
    | { kind: 'idle' }
    | { kind: 'loading' }
    | { kind: 'ready'; options: MethodOption[] }
    | { kind: 'error'; error: unknown };

type MethodOptionsResult = {
    key: string;
    state: MethodOptionsState;
};

export function useMethodOptions(workspaceId: string, sessionId: string, enabled: boolean): MethodOptionsState {
    const key = `${workspaceId}\u0000${sessionId}`;
    const [result, setResult] = useState<MethodOptionsResult | null>(null);

    useEffect(() => {
        if (!enabled) return;

        const controller = new AbortController();
        let active = true;
        getMethodOptions(workspaceId, sessionId, controller.signal)
            .then(options => {
                if (active) setResult({key, state: {kind: 'ready', options}});
            })
            .catch(error => {
                if (active) setResult({key, state: {kind: 'error', error}});
            });

        return () => {
            active = false;
            controller.abort();
        };
    }, [enabled, key, workspaceId, sessionId]);

    return result?.key === key ? result.state : {kind: enabled ? 'loading' : 'idle'};
}
