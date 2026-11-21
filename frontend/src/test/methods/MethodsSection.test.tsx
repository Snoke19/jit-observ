import {cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {createMemoryRouter, Outlet, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import {methodsLoader} from '@/features/workbench/methods/methodsLoader.ts';
import MethodsErrorBoundary from '@/features/workbench/methods/MethodsErrorBoundary.tsx';
import {seedMethod, seedReport} from './seeds.ts';
import type {CompiledMethodsReport} from '@/lib/api/types.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

/**
 * Routes fetch calls by URL, as the server does: `/methods/packages` answers
 * with the package counts, everything else with the given methods response.
 * Each call receives a fresh Response (a Response body can be read once).
 */
function mockSessionEndpoints(
    methods: () => Response,
    packages: () => Response = () => jsonResponse({}),
): void {
    fetchMock.mockImplementation((input: RequestInfo | URL) =>
        Promise.resolve(String(input).includes('/methods/packages') ? packages() : methods()));
}

const populatedReport = seedReport([
    seedMethod({
        signature: 'com.demo.Alpha',
        methodName: 'compute',
        returnTypeName: 'int',
        paramTypeNames: ['int', 'String'],
    }),
    seedMethod({
        signature: 'com.demo.Beta',
        methodName: 'step',
        lastCompiler: 'C1',
        lastLevel: 'LEVEL_3',
        compileStartSeconds: 1.0,
        methodEmitSeconds: 4.0,
    }),
]);

const packageReport = seedReport([
    seedMethod({signature: 'alpha.one.Worker', methodName: 'alphaWorker'}),
    seedMethod({signature: 'beta.two.Worker', methodName: 'betaWorker'}),
    seedMethod({signature: 'gamma.three.Worker', methodName: 'gammaWorker'}),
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
    it('requests the methods and packages endpoints of the URL session', async () => {
        mockSessionEndpoints(() => jsonResponse(populatedReport));
        renderSection();

        await waitFor(() => {
            expect(fetchMock).toHaveBeenCalledWith(
                'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods',
                expect.objectContaining({signal: expect.any(AbortSignal)}),
            );
            expect(fetchMock).toHaveBeenCalledWith(
                'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/packages',
                expect.objectContaining({signal: expect.any(AbortSignal)}),
            );
        });
    });

    it('renders statistics and method rows from the report', async () => {
        mockSessionEndpoints(() => jsonResponse(populatedReport));
        renderSection();

        const computeName = await screen.findByText('compute');
        expect(computeName.closest('td')?.textContent).toContain('int compute(int, String)');
        const stepName = screen.getByText('step');
        expect(stepName.closest('td')?.textContent).toContain('void step()');

        expect(screen.getByText('Compiled methods')).not.toBeNull();
        expect(screen.getByText('Compilation attempts')).not.toBeNull();
        expect(screen.getByText('Emitted nmethods')).not.toBeNull();

        const rows = screen.getAllByRole('row');
        expect(rows.length).toBe(3); // header + 2 methods
    });

    it('renders the empty state when the report lists no methods', async () => {
        mockSessionEndpoints(() => jsonResponse(seedReport([], {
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
        mockSessionEndpoints(() => jsonResponse({code: 'SESSION_NOT_FOUND', message: 'no such session'}, 404));
        renderSection();

        expect(await screen.findByText('Session not found.')).not.toBeNull();
        expect(screen.queryByRole('button', {name: 'Retry'})).toBeNull();
    });

    it('maps REPORT_READ_FAILED to the unavailable notice with retry', async () => {
        mockSessionEndpoints(() => jsonResponse({code: 'REPORT_READ_FAILED', message: 'not done'}, 404));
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
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            if (String(input).includes('/methods/packages')) {
                return Promise.resolve(jsonResponse({}));
            }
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

describe('MethodsSection package filtering', () => {
    /**
     * Simulates the server contract: `/methods/packages` always reports the
     * unfiltered session packages; `/methods` filters its rows by the
     * comma-separated `packageFilter` tokens (OR, boundary-aware prefix) and
     * keeps the report-level counters global.
     */
    function mockPackageServer(): void {
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods/packages')) {
                return Promise.resolve(jsonResponse({
                    alpha: 1,
                    'alpha.one': 1,
                    beta: 1,
                    'beta.two': 1,
                    gamma: 1,
                    'gamma.three': 1,
                }));
            }

            const filter = new URL(url).searchParams.get('packageFilter');
            const tokens = filter ? filter.split(',').map(token => token.trim()).filter(Boolean) : [];
            const methods = packageReport.methods.filter(method =>
                method.signature !== null
                && (tokens.length === 0
                    || tokens.some(token => method.signature!.startsWith(`${token}.`))));
            const report: CompiledMethodsReport = {...packageReport, methods};
            return Promise.resolve(jsonResponse(report));
        });
    }

    function requestedUrls(): string[] {
        return fetchMock.mock.calls.map(([input]) => decodeURIComponent(String(input)));
    }

    function lastMethodsRequest(): string {
        const urls = requestedUrls().filter(url => url.includes('/methods') && !url.includes('/methods/packages'));
        const last = urls[urls.length - 1];
        if (!last) throw new Error('no methods request recorded');
        return last;
    }

    function packageInput() {
        return screen.getByRole('combobox', {name: 'Filter by package'});
    }

    function searchCount(): string {
        const searchInput = screen.getByPlaceholderText('Search...');
        const group = searchInput.closest('[data-slot=input-group]');
        if (!group) throw new Error('search input group not found');
        return group.textContent ?? '';
    }

    afterEach(() => {
        cleanup();
    });

    it('narrows the table to the selected package and updates the visible count', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));

        // The loader refetch runs asynchronously; wait for the filtered table.
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());
        expect(screen.getByText('alphaWorker')).not.toBeNull();
        expect(screen.queryByText('gammaWorker')).toBeNull();
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one');
        expect(searchCount()).toBe('1 / 3');
    });

    it('matches methods across several tokens (OR semantics) via the typed value', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));
        // Let the first token's navigation settle before adding the second one.
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        // No suggestion is highlighted after typing, so Enter adds the typed value itself.
        const typedInput = packageInput();
        fireEvent.change(typedInput, {target: {value: 'beta'}});
        fireEvent.keyDown(typedInput, {key: 'Enter'});

        // betaWorker returns once 'beta' joins the filter.
        await waitFor(() => expect(screen.getByText('betaWorker')).not.toBeNull());
        expect(screen.getByText('alphaWorker')).not.toBeNull();
        expect(screen.queryByText('gammaWorker')).toBeNull();
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one,beta');
        expect(searchCount()).toBe('2 / 3');
    });

    it('shows the chosen chip before the filtered fetch resolves', async () => {
        let resolveFiltered: (response: Response) => void = () => {
        };
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods/packages')) {
                return Promise.resolve(jsonResponse({alpha: 1, 'alpha.one': 1, beta: 1, 'beta.two': 1}));
            }
            if (url.includes('packageFilter=')) {
                return new Promise<Response>(resolve => {
                    resolveFiltered = resolve;
                });
            }
            return Promise.resolve(jsonResponse(packageReport));
        });
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));

        // The chip renders immediately; the server-filtered table arrives later.
        expect(screen.getByRole('button', {name: 'Remove package alpha.one'})).not.toBeNull();

        resolveFiltered(jsonResponse({
            ...packageReport,
            methods: packageReport.methods.filter(method => method.signature?.startsWith('alpha.one.')),
        }));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());
        expect(screen.getByText('alphaWorker')).not.toBeNull();
    });

    it('keeps a single chip when the same package is selected twice', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));
        await waitFor(() => expect(screen.getAllByRole('button', {name: 'Remove package alpha.one'})).toHaveLength(1));

        const typedInput = packageInput();
        fireEvent.change(typedInput, {target: {value: 'alpha.one'}});
        fireEvent.keyDown(typedInput, {key: 'Enter'});

        expect(screen.getAllByRole('button', {name: 'Remove package alpha.one'})).toHaveLength(1);
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one');
    });

    it('restores the removed package as soon as its chip is removed', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Remove package alpha.one'}));

        expect(await screen.findByText('betaWorker')).not.toBeNull();
        expect(screen.getByText('gammaWorker')).not.toBeNull();
        expect(lastMethodsRequest()).not.toContain('packageFilter');
        expect(searchCount()).toBe('3');
    });

    it('restores the full table when all tokens are cleared', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Clear all package filters'}));

        expect(await screen.findByText('betaWorker')).not.toBeNull();
        expect(screen.getByText('gammaWorker')).not.toBeNull();
        expect(lastMethodsRequest()).not.toContain('packageFilter');
        expect(searchCount()).toBe('3');
        expect(screen.queryByRole('button', {name: 'Clear all package filters'})).toBeNull();
    });

    it('clears the search and the package filters independently', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        fireEvent.change(input, {target: {value: 'alpha'}});
        fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        const searchInput = screen.getByPlaceholderText('Search...') as HTMLInputElement;
        fireEvent.change(searchInput, {target: {value: 'alphaWorker'}});

        // Clearing the search keeps the package chip and its server filter.
        fireEvent.click(screen.getByRole('button', {name: 'Clear search'}));
        expect(searchInput.value).toBe('');
        expect(screen.getByRole('button', {name: 'Remove package alpha.one'})).not.toBeNull();
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one');

        // Clearing the package chips keeps the search text.
        fireEvent.change(searchInput, {target: {value: 'beta'}});
        fireEvent.click(screen.getByRole('button', {name: 'Clear all package filters'}));
        expect(searchInput.value).toBe('beta');
        expect(await screen.findByText('betaWorker')).not.toBeNull();
        expect(screen.queryByText('alphaWorker')).toBeNull();
    });
});
