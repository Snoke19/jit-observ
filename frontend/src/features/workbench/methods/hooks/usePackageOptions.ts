import {useEffect, useState} from 'react';
import {getMethodPackages} from '@/lib/api/methods.ts';
import type {PackageOption} from '@/lib/api/types.ts';

export type PackageOptionsState =
    | { kind: 'loading' }
    | { kind: 'disabled' }
    | { kind: 'ready'; packages: PackageOption[] }
    | { kind: 'error'; error: unknown };

type PackageOptionsResult = {
    key: string;
    state: PackageOptionsState;
};

export function usePackageOptions(workspaceId: string, sessionId: string, enabled: boolean): PackageOptionsState {
    // shortcut: retry after a package-endpoint error relies on the error boundary re-mounting
    // this component (which resets hook state and fires a new fetch). If the recovery strategy
    // ever switches to an in-place reset without re-mount, add an explicit retry counter to the key.
    const key = enabled ? `${workspaceId}\u0000${sessionId}` : null;
    const [result, setResult] = useState<PackageOptionsResult | null>(null);

    useEffect(() => {
        if (key === null) return;

        const controller = new AbortController();
        let active = true;
        getMethodPackages(workspaceId, sessionId, controller.signal)
            .then(packages => {
                if (active) setResult({key, state: {kind: 'ready', packages}});
            })
            .catch(error => {
                if (active) setResult({key, state: {kind: 'error', error}});
            });

        return () => {
            active = false;
            controller.abort();
        };
    }, [key, workspaceId, sessionId]);

    if (key === null) return {kind: 'disabled'};
    return result?.key === key ? result.state : {kind: 'loading'};
}
