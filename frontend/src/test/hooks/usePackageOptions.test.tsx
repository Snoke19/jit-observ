import {renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {usePackageOptions} from '@/features/workbench/methods/hooks/usePackageOptions.ts';
import {ApiError} from '@/lib/api/client.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

type Props = {
    workspaceId: string;
    sessionId: string;
    enabled: boolean;
};

function renderOptions(initialProps: Props) {
    return renderHook(
        ({workspaceId, sessionId, enabled}: Props) => usePackageOptions(workspaceId, sessionId, enabled),
        {initialProps},
    );
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
});

afterEach(() => {
    vi.unstubAllGlobals();
});

describe('usePackageOptions', () => {
    it('loads packages and reuses them across rerenders for the same workspace/session', async () => {
        fetchMock.mockResolvedValue(jsonResponse({alpha: 1}));
        const {result, rerender} = renderOptions({workspaceId: 'ws-1', sessionId: 'sess-1', enabled: true});

        expect(result.current).toEqual({kind: 'loading'});
        await waitFor(() => expect(result.current).toEqual({
            kind: 'ready',
            packages: [{name: 'alpha', count: 1}],
        }));
        expect(fetchMock).toHaveBeenCalledTimes(1);

        rerender({workspaceId: 'ws-1', sessionId: 'sess-1', enabled: true});
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('refetches when the workspace or session changes', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL) => Promise.resolve(
            jsonResponse(String(input).includes('sess-2') ? {beta: 2} : {alpha: 1}),
        ));
        const {result, rerender} = renderOptions({workspaceId: 'ws-1', sessionId: 'sess-1', enabled: true});
        await waitFor(() => expect(result.current).toEqual({
            kind: 'ready',
            packages: [{name: 'alpha', count: 1}],
        }));

        rerender({workspaceId: 'ws-2', sessionId: 'sess-2', enabled: true});
        expect(result.current).toEqual({kind: 'loading'});
        await waitFor(() => expect(result.current).toEqual({
            kind: 'ready',
            packages: [{name: 'beta', count: 2}],
        }));
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('exposes package request failures as error state', async () => {
        fetchMock.mockResolvedValue(jsonResponse({code: 'SESSION_NOT_FOUND', message: 'gone'}, 404));
        const {result} = renderOptions({workspaceId: 'ws-1', sessionId: 'sess-1', enabled: true});

        await waitFor(() => expect(result.current.kind).toBe('error'));
        expect(result.current).toMatchObject({kind: 'error', error: expect.any(ApiError)});
    });

    it('aborts the in-flight package request on unmount', async () => {
        let signal: AbortSignal | undefined;
        fetchMock.mockImplementation((_input: RequestInfo | URL, init?: RequestInit) => {
            signal = init?.signal ?? undefined;
            return new Promise<Response>(() => {
            });
        });
        const {unmount} = renderOptions({workspaceId: 'ws-1', sessionId: 'sess-1', enabled: true});
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));

        unmount();

        expect(signal?.aborted).toBe(true);
    });

    it('returns disabled state without fetching when disabled', () => {
        const {result} = renderOptions({workspaceId: 'ws-1', sessionId: 'sess-1', enabled: false});

        expect(result.current).toEqual({kind: 'disabled'});
        expect(fetchMock).not.toHaveBeenCalled();
    });
});
