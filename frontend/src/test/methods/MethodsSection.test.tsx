import {cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {createMemoryRouter, Outlet, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import {methodsLoader} from '@/features/workbench/methods/methodsLoader.ts';
import MethodsErrorBoundary from '@/features/workbench/methods/MethodsErrorBoundary.tsx';
import {seedMethod, seedReport} from './seeds.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

const populatedReport = seedReport([
    seedMethod({signature: 'com.demo.Alpha', methodName: 'compute'}),
    seedMethod({
        signature: 'com.demo.Beta',
        methodName: 'step',
        lastCompiler: 'C1',
        lastLevel: 'LEVEL_3',
        compileStartSeconds: 1.0,
        methodEmitSeconds: 4.0,
    }),
]);

function SessionStub() {
    return <Outlet/>;
}

function renderSection() {
    const router = createMemoryRouter([
        {
            path: '/workspaces/:workspaceId/sessions/:sessionId',
            Component: SessionStub,
            HydrateFallback: () => null,
            children: [
                {index: true, Component: () => <p>overview</p>},
                {
                    path: 'methods',
                    loader: methodsLoader,
                    Component: MethodsSection,
                    ErrorBoundary: MethodsErrorBoundary,
                },
            ],
        },
    ], {initialEntries: ['/workspaces/ws-1/sessions/sess-1/methods']});
    render(<RouterProvider router={router}/>);
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

describe('MethodsSection', () => {
    it('requests the methods endpoint of the URL session', async () => {
        fetchMock.mockResolvedValue(jsonResponse(populatedReport));
        renderSection();

        await waitFor(() => {
            expect(fetchMock).toHaveBeenCalledWith(
                'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods',
                expect.objectContaining({signal: expect.any(AbortSignal)}),
            );
        });
    });

    it('renders statistics and method rows from the report', async () => {
        fetchMock.mockResolvedValue(jsonResponse(populatedReport));
        renderSection();

        expect(await screen.findByText('compute')).not.toBeNull();
        expect(screen.getByText('step')).not.toBeNull();

        expect(screen.getByText('Compiled methods')).not.toBeNull();
        expect(screen.getByText('Compilation attempts')).not.toBeNull();
        expect(screen.getByText('Emitted nmethods')).not.toBeNull();

        const rows = screen.getAllByRole('row');
        expect(rows.length).toBe(3); // header + 2 methods
    });

    it('renders the empty state when the report lists no methods', async () => {
        fetchMock.mockResolvedValue(jsonResponse(seedReport([], {
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
            c2Count: 0,
            nativeBytesKnown: 0,
        })));
        renderSection();

        expect(await screen.findByText('No compilation attempts were recorded for this session.')).not.toBeNull();
    });

    it('maps SESSION_NOT_FOUND to a stale-URL error without retry', async () => {
        fetchMock.mockResolvedValue(jsonResponse({code: 'SESSION_NOT_FOUND', message: 'no such session'}, 404));
        renderSection();

        expect(await screen.findByText('Session not found.')).not.toBeNull();
        expect(screen.queryByRole('button', {name: 'Retry'})).toBeNull();
    });

    it('maps REPORT_READ_FAILED to the unavailable notice with retry', async () => {
        fetchMock.mockResolvedValue(jsonResponse({code: 'REPORT_READ_FAILED', message: 'not done'}, 404));
        renderSection();

        expect(await screen.findByText(/needs a completed session report/)).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Retry'})).not.toBeNull();
    });

    it('renders network failures with the methods-specific error copy', async () => {
        fetchMock.mockRejectedValue(new TypeError('connection refused'));
        renderSection();

        expect(await screen.findByText('Failed to load compiled methods')).not.toBeNull();
        expect(screen.getByText('Network request failed: connection refused')).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Retry'})).not.toBeNull();
    });

    it('recovers through Retry, which revalidates the methods route', async () => {
        let methodsRequests = 0;
        fetchMock.mockImplementation(() => {
            methodsRequests += 1;
            return methodsRequests === 1
                ? Promise.resolve(jsonResponse({code: 'STORAGE_ERROR', message: 'report store down'}, 500))
                : Promise.resolve(jsonResponse(populatedReport));
        });
        renderSection();

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('report store down (HTTP 500)');

        fireEvent.click(within(alert).getByRole('button', {name: 'Retry'}));

        expect(await screen.findByText('compute')).not.toBeNull();
        expect(methodsRequests).toBe(2);
    });

    it('navigates back to the session overview from the methods boundary', async () => {
        fetchMock.mockRejectedValue(new TypeError('connection refused'));
        renderSection();

        const alert = await screen.findByRole('alert');
        fireEvent.click(within(alert).getByRole('button', {name: /Back to Overview/i}));

        expect(await screen.findByText('overview')).not.toBeNull();
    });
});
