import {act, cleanup, fireEvent, render, screen, within} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import {appRoutes} from '../app/router.tsx';

const fetchMock = vi.fn();

function renderApp() {
    const router = createMemoryRouter(appRoutes(), {initialEntries: ['/workspaces']});
    return render(<RouterProvider router={router}/>);
}

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function seedSummary(overrides: Partial<WorkspaceSummary> = {}): WorkspaceSummary {
    return {
        id: 'ws-1',
        name: 'alpha',
        description: 'first workspace',
        createdAt: '2026-10-06T10:00:00Z',
        sessionCount: 2,
        ...overrides,
    };
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('workspace loading', () => {
    it('shows loading while the request is pending', () => {
        fetchMock.mockReturnValueOnce(new Promise<Response>(() => {
        }));
        renderApp();

        // Initial loader navigations are held by the route's hydration fallback.
        expect(screen.getByText('Loading workspaces...')).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
    });

    it('fetches workspaces on mount and renders rows', async () => {
        fetchMock.mockResolvedValueOnce(
            jsonResponse([seedSummary(), seedSummary({id: 'ws-2', name: 'beta'})]),
        );
        renderApp();

        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(screen.getByText('beta')).not.toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls[0][0]).toBe(
            'http://localhost:8080/api/workspaces',
        );
        expect(screen.queryByText(/loading workspaces/i)).toBeNull();
    });

    it('shows the empty-list message after loading an empty list', async () => {
        fetchMock.mockResolvedValueOnce(jsonResponse([]));
        renderApp();

        expect(
            await screen.findByText('No workspaces yet'),
        ).not.toBeNull();
        expect(screen.queryByText(/loading workspaces/i)).toBeNull();
    });

    it('shows the error panel on unexpected network failure', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        renderApp();

        await screen.findByText(/failed to load workspaces/i);
        expect(screen.getByText(/Network request failed: connection refused/i)).not.toBeNull();
        expect(screen.queryByText(/HTTP 0/i)).toBeNull();
    });

    it('reloads through Retry after a failed request', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        fetchMock.mockResolvedValueOnce(jsonResponse([seedSummary()]));

        renderApp();

        fireEvent.click(await screen.findByRole('button', {name: /retry/i}));

        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('keeps the backend session count while the session list loads', async () => {
        fetchMock
            .mockResolvedValueOnce(
                jsonResponse([seedSummary({sessionCount: 3})]),
            )
            .mockReturnValueOnce(new Promise<Response>(() => {
            }));

        renderApp();

        await screen.findByText('alpha');
        await act(async () => {
            fireEvent.click(screen.getByRole('button', {name: /open workspace/i}));
        });

        // The session-list navigation is blocked by its pending loader; the
        // workspace page keeps showing the backend count meanwhile.
        const row = await screen.findByRole('row', {name: /alpha/});
        expect(within(row).getByText('3')).not.toBeNull();
        expect(screen.queryByText('session-one')).toBeNull();
    });

    it('does not update state after unmount aborts the request', async () => {
        let resolveLoad!: (value: Response) => void;
        fetchMock.mockReturnValueOnce(
            new Promise<Response>((resolve) => {
                resolveLoad = resolve;
            }),
        );
        const router = createMemoryRouter(appRoutes(), {initialEntries: ['/workspaces']});
        const {unmount} = render(<RouterProvider router={router}/>);
        const init = fetchMock.mock.calls[0][1] as RequestInit | undefined;
        const signal = init?.signal as AbortSignal | undefined;

        // RouterProvider does not own the router lifecycle; disposing aborts
        // the pending loader request.
        unmount();
        router.dispose();
        expect(signal?.aborted).toBe(true);
        resolveLoad(jsonResponse([seedSummary()]));
        await act(async () => {
        });
        expect(screen.queryByText('alpha')).toBeNull();
    });
});

