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
    | { key: string; status: 'ready'; data: T; controller: AbortController }
    | { key: string; status: 'error'; error: unknown; controller: AbortController };

export function useAsyncResource<T>({key, request, auto = false, revision}: UseAsyncResourceOptions<T>) {
    const [entry, setEntry] = useState<ResourceEntry<T> | null>(null);
    const requestRef = useRef<ResourceEntry<T> | null>(null);

    const start = useCallback(() => {
        if (key === null) return null;

        const previous = requestRef.current;
        previous?.controller.abort();

        const controller = new AbortController();
        const previousData = previous !== null && previous.key === key && previous.status !== 'error'
            ? previous.data
            : undefined;
        requestRef.current = {key, status: 'loading', data: previousData, controller};

        const isCurrent = () =>
            requestRef.current?.status === 'loading' && requestRef.current.controller === controller;

        request(controller.signal)
            .then(data => {
                if (controller.signal.aborted || !isCurrent()) return;
                requestRef.current = {key, status: 'ready', data, controller};
                setEntry({key, status: 'ready', data, controller});
            })
            .catch((error: unknown) => {
                if (controller.signal.aborted || !isCurrent()) return;
                if (previousData !== undefined) {
                    requestRef.current = {key, status: 'ready', data: previousData, controller};
                    setEntry({key, status: 'ready', data: previousData, controller});
                } else {
                    requestRef.current = {key, status: 'error', error, controller};
                    setEntry({key, status: 'error', error, controller});
                }
            });

        return controller;
    }, [key, request]);

    const load = useCallback(() => {
        if (key === null) return;
        const current = requestRef.current;
        if (current !== null && current.key === key) {
            if (current.status === 'ready') return;
            if (current.status === 'loading' && !current.controller.signal.aborted) return;
        }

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
        return () => requestRef.current?.controller.abort();
    }, [auto, key, revision, start]);

    const current = entry !== null && entry.key === key &&
    !(entry.status === 'loading' && entry.controller.signal.aborted)
        ? entry : null;

    const status = current?.status ?? 'idle';
    const data = current !== null && current.status !== 'error' ? current.data : undefined;
    const error = current?.status === 'error' ? current.error : null;

    return {status, data, error, load};
}
