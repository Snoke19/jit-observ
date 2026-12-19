import {useEffect, useRef, useState} from 'react';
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

const DISABLED: PackageOptionsState = {kind: 'disabled'};
const LOADING: PackageOptionsState = {kind: 'loading'};

export function usePackageOptions(workspaceId: string, sessionId: string, enabled: boolean): PackageOptionsState {
    const key = enabled ? `${workspaceId}\u0000${sessionId}` : null;
    const [result, setResult] = useState<PackageOptionsResult | null>(null);
    const resultRef = useRef<PackageOptionsResult | null>(null);

    useEffect(() => {
        if (key === null) return;
        if (resultRef.current?.key === key) return;

        const controller = new AbortController();
        let active = true;
        getMethodPackages(workspaceId, sessionId, controller.signal)
            .then(packages => {
                if (!active) return;
                const next: PackageOptionsResult = {key, state: {kind: 'ready', packages}};
                resultRef.current = next;
                setResult(next);
            })
            .catch(error => {
                if (!active) return;
                const next: PackageOptionsResult = {key, state: {kind: 'error', error}};
                resultRef.current = next;
                setResult(next);
            });

        return () => {
            active = false;
            controller.abort();
        };
    }, [key, workspaceId, sessionId]);

    if (key === null) return DISABLED;
    return result?.key === key ? result.state : LOADING;
}