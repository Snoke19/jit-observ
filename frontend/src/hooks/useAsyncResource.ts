import {useCallback, useEffect, useRef, useState} from 'react';

type UseAsyncResourceOptions<T> = {
    /** Identity of the current resource. Data/errors for other keys are hidden; null disables loading. */
    key: string | null;
    /** Performs the request for the current key. Should be stable (useCallback). */
    request: (signal: AbortSignal) => Promise<T>;
    /** Fetch automatically when key or revision changes. */
    auto?: boolean;
    /** Changing this retriggers autoloading without invalidating same-key data. */
    revision?: number;
};

type ResourceEntry<T> =
    | { key: string; status: 'loading'; data: T | undefined; controller: AbortController }
    | { key: string; status: 'ready'; data: T }
    | { key: string; status: 'error'; error: unknown };

export function useAsyncResource<T>({key, request, auto = false, revision}: UseAsyncResourceOptions<T>) {
    const [entry, setEntry] = useState<ResourceEntry<T> | null>(null);
    const controllerRef = useRef<AbortController | null>(null);

    const start = useCallback(() => {
        if (key === null) return null;

        controllerRef.current?.abort();
        const controller = new AbortController();
        controllerRef.current = controller;

        request(controller.signal)
            .then(data => {
                if (controller.signal.aborted || controllerRef.current !== controller) return;
                setEntry({key, status: 'ready', data});
            })
            .catch((error: unknown) => {
                if (controller.signal.aborted || controllerRef.current !== controller) return;
                setEntry(prev => {
                    if (prev !== null && prev.key === key && prev.status !== 'error' && prev.data !== undefined) {
                        return {key, status: 'ready', data: prev.data};
                    }
                    return {key, status: 'error', error};
                });
            });

        return controller;
    }, [key, request]);

    const load = useCallback(() => {
        if (key === null) return;
        const controller = start();
        if (controller === null) return;
        setEntry(prev => {
            const previousData = prev !== null && prev.key === key && prev.status !== 'error'
                ? prev.data
                : undefined;
            return {key, status: 'loading', data: previousData, controller};
        });
    }, [key, start]);

    useEffect(() => {
        if (auto && key !== null) start();
        return () => controllerRef.current?.abort();
    }, [auto, key, revision, start]);

    const current = entry !== null && entry.key === key &&
    !(entry.status === 'loading' && entry.controller.signal.aborted)
        ? entry : null;

    const status = current?.status ?? 'idle';
    const data = current !== null && current.status !== 'error' ? current.data : undefined;
    const error = current?.status === 'error' ? current.error : null;

    return {status, data, error, load};
}
