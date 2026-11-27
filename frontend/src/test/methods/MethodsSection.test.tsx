import {act, cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {createMemoryRouter, Outlet, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import {METHODS_ROUTE_ID, methodsLoader} from '@/features/workbench/methods/methodsLoader.ts';
import MethodsErrorBoundary from '@/features/workbench/methods/MethodsErrorBoundary.tsx';
import {methodLoader} from '@/features/workbench/methods/details/methodLoader.ts';
import MethodDetailsSection from '@/features/workbench/methods/details/MethodDetailsSection.tsx';
import MethodDetailsErrorBoundary from '@/features/workbench/methods/details/MethodDetailsErrorBoundary.tsx';
import {seedMethod, seedReport} from './seeds.ts';
import type {CompiledMethodsReport, MethodPackageCounts} from '@/lib/api/types.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

const EMPTY_PACKAGES: MethodPackageCounts = {};

/**
 * Routes fetch calls by URL, as the server does: `/methods-packages` answers
 * with the package counts (MethodPackageCounts), everything else with the given methods response.
 * Each call receives a fresh Response (a Response body can be read once).
 */
function mockSessionEndpoints(
    methods: () => Response,
    packages: (() => Response) | MethodPackageCounts = () => jsonResponse(EMPTY_PACKAGES),
): void {
    const packagesResponse = typeof packages === 'function' ? packages : () => jsonResponse(packages);
    fetchMock.mockImplementation((input: RequestInfo | URL) =>
        Promise.resolve(String(input).includes('/methods-packages') ? packagesResponse() : methods()));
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

function createSectionRouter() {
    return createMemoryRouter([
        {
            path: '/workspaces/:workspaceId/sessions/:sessionId',
            Component: SessionStub,
            HydrateFallback: () => null,
            children: [
                {index: true, Component: () => <p>overview</p>},
                {
                    path: 'methods',
                    id: METHODS_ROUTE_ID,
                    loader: methodsLoader,
                    Component: MethodsSection,
                    ErrorBoundary: MethodsErrorBoundary,
                    children: [
                        {
                            path: ':methodId',
                            loader: methodLoader,
                            Component: MethodDetailsSection,
                            ErrorBoundary: MethodDetailsErrorBoundary,
                        },
                    ],
                },
            ],
        },
    ], {initialEntries: ['/workspaces/ws-1/sessions/sess-1/methods']});
}

function renderSection() {
    const router = createSectionRouter();
    render(<RouterProvider router={router}/>);
    return router;
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.useRealTimers();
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
                'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods-packages',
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

    it('opens fetched method details and returns to the list', async () => {
        const method = populatedReport.methods[0];
        const detail = {
            uuid: method.methodId,
            methodName: method.methodName,
            signature: method.signature,
            returnTypeName: method.returnTypeName,
            paramTypeNames: method.paramTypeNames,
            compilationTimelineEntries: [
                {
                    compileId: '42', failureReason: null, failed: false, stale: false, compiler: 'C2',
                    compilationKind: null, level: 'LEVEL_4', queuedSeconds: 1,
                    compileStartSeconds: 1.5, methodEmitSeconds: 2, iicount: 1000, nativeSize: 64,
                },
                {
                    compileId: '43', failureReason: 'stale task', failed: true, stale: true, compiler: 'C1',
                    compilationKind: 'OSR', level: 'LEVEL_3', queuedSeconds: 3,
                    compileStartSeconds: 3.5, methodEmitSeconds: null, iicount: 2000, nativeSize: null,
                },
            ],
        };
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) return Promise.resolve(jsonResponse({}));
            if (url.endsWith(`/methods/${method.methodId}`)) return Promise.resolve(jsonResponse(detail));
            return Promise.resolve(jsonResponse(populatedReport));
        });
        const router = renderSection();

        fireEvent.click((await screen.findByText('compute')).closest('td')!);

        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();
        // The list stays mounted but hidden while the detail is open, so its
        // state survives the round trip.
        expect(screen.getByText('Compiled methods').closest('div[hidden]')).not.toBeNull();
        expect(await screen.findByText('com.demo.Alpha.compute(int, String)')).not.toBeNull();
        expect(screen.getByText('stale task')).not.toBeNull();
        expect(screen.getAllByText('#43').length).toBeGreaterThan(0);
        expect(screen.getByRole('region', {name: 'Compilation attempts'})).not.toBeNull();
        // The hidden table also shows the seeded 1,000 iicount; the attempt's
        // own value must come from the attempts table.
        expect(within(screen.getByRole('region', {name: 'Compilation attempts'})).getByText('1,000')).not.toBeNull();
        expect(screen.getAllByText('Stale').length).toBeGreaterThan(0);
        expect(fetchMock).toHaveBeenCalledWith(
            `http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/${method.methodId}`,
            expect.objectContaining({signal: expect.any(AbortSignal)}),
        );

        // Breadcrumbs are the way back: the 'Compiled Methods' crumb links to
        // the section path.
        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1/methods');
        });

        expect(await screen.findByText('Compiled methods')).not.toBeNull();
        expect(screen.getByText('Compiled methods').closest('div[hidden]')).toBeNull();
        expect(await screen.findByText('compute')).not.toBeNull();
    });

    it('keeps the table page across a detail round trip', {timeout: 30000}, async () => {
        // 250 methods make the table paginate (PAGE_SIZE 100); names are
        // zero-padded so the default name sort puts C200 first on page 3.
        const largeReport = seedReport(Array.from({length: 250}, (_, index) =>
            seedMethod({signature: `com.demo.C${String(index).padStart(3, '0')}`}),
        ));
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) return Promise.resolve(jsonResponse({}));
            if (/\/methods\/[^/?]+$/.test(url)) {
                return Promise.resolve(jsonResponse({
                    uuid: 'detail-1', methodName: 'run', signature: 'com.demo.C200',
                    returnTypeName: 'void', paramTypeNames: [], compilationTimelineEntries: [],
                }));
            }
            return Promise.resolve(jsonResponse(largeReport));
        });
        const router = renderSection();

        // A 250-row table stretches past the global 3s wait under full-suite
        // worker load; these two transitions get their own budget.
        expect(await screen.findByText('Showing 1–100 of 250', {}, {timeout: 10000})).not.toBeNull();
        fireEvent.click(screen.getByRole('button', {name: 'Next page'}));
        fireEvent.click(screen.getByRole('button', {name: 'Next page'}));
        expect(screen.getByText('Showing 201–250 of 250')).not.toBeNull();

        const c200Row = screen.getByText('C200').closest('tr');
        if (!c200Row) throw new Error('method row not found');
        fireEvent.click(c200Row.querySelectorAll('td')[0]);
        expect(await screen.findByRole('heading', {name: 'Method Details'}, {timeout: 10000})).not.toBeNull();

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1/methods');
        });

        expect(screen.getByText('Showing 201–250 of 250')).not.toBeNull();
        expect(screen.getByText('C200')).not.toBeNull();
    });

    it('shows a notice when compilation attempts have no timestamps', async () => {
        const method = populatedReport.methods[0];
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) return Promise.resolve(jsonResponse({}));
            if (url.endsWith(`/methods/${method.methodId}`)) {
                return Promise.resolve(jsonResponse({
                    uuid: method.methodId,
                    methodName: method.methodName,
                    signature: method.signature,
                    returnTypeName: method.returnTypeName,
                    paramTypeNames: null,
                    compilationTimelineEntries: [{
                        compileId: '44', failureReason: null, failed: false, stale: false, compiler: 'C2',
                        compilationKind: null, level: 'LEVEL_4', queuedSeconds: null,
                        compileStartSeconds: null, methodEmitSeconds: null, iicount: null, nativeSize: null,
                    }],
                }));
            }
            return Promise.resolve(jsonResponse(populatedReport));
        });
        renderSection();

        fireEvent.click((await screen.findByText('compute')).closest('td')!);

        const timeline = await screen.findByRole('region', {name: 'Method compilation timeline'});
        expect(await within(timeline).findByText('No non-negative compilation timestamps are available.')).not.toBeNull();
        expect(within(timeline).queryByLabelText('Timeline legend')).toBeNull();
        expect(timeline.textContent).not.toContain('0 s');

        // Missing values speak one language in the attempts table: every
        // missing cell falls back to '—' (never the shared formatter's 'N/A').
        const attempts = screen.getByRole('region', {name: 'Compilation attempts'});
        // Kind, Queued, Task start, Emitted, iicount and Native size all fall
        // back to the same placeholder.
        expect(within(attempts).getAllByText('—')).toHaveLength(6);
        expect(within(attempts).queryByText('N/A')).toBeNull();
    });

    it('scales late compilation attempts to the method time window', async () => {
        const method = populatedReport.methods[0];
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) return Promise.resolve(jsonResponse({}));
            if (url.endsWith(`/methods/${method.methodId}`)) {
                return Promise.resolve(jsonResponse({
                    uuid: method.methodId,
                    methodName: method.methodName,
                    signature: method.signature,
                    returnTypeName: method.returnTypeName,
                    paramTypeNames: method.paramTypeNames,
                    compilationTimelineEntries: [{
                        compileId: '45', failureReason: null, failed: false, stale: false, compiler: 'C2',
                        compilationKind: null, level: 'LEVEL_4', queuedSeconds: 300,
                        compileStartSeconds: 300.1, methodEmitSeconds: 300.2, iicount: null, nativeSize: null,
                    }],
                }));
            }
            return Promise.resolve(jsonResponse(populatedReport));
        });
        renderSection();

        fireEvent.click((await screen.findByText('compute')).closest('td')!);

        const timeline = await screen.findByRole('region', {name: 'Method compilation timeline'});
        const queued = within(timeline).getByText('Queued at 300 s').closest('circle')!;
        const started = within(timeline).getByText('Task started at 300.1 s').closest('rect')!;
        const installed = within(timeline).getByText('nmethod installed at 300.2 s').closest('circle')!;

        const queuedCx = Number.parseFloat(queued.getAttribute('cx')!);
        const startedCx = Number.parseFloat(started.getAttribute('x')!) + 4.5;
        const installedCx = Number.parseFloat(installed.getAttribute('cx')!);

        expect(queuedCx).toBeGreaterThan(1000);
        expect(queuedCx).toBeLessThan(startedCx);
        expect(startedCx).toBeLessThan(installedCx);
        expect(installedCx).toBeLessThan(1100);
        expect(within(timeline).getByText(/Time starts at 0 seconds\./)).not.toBeNull();
    });

    it('allows retrying a failed method-detail request', async () => {
        const methodId = populatedReport.methods[0].methodId;
        let detailRequests = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) return Promise.resolve(jsonResponse({}));
            if (url.endsWith(`/methods/${methodId}`)) {
                detailRequests += 1;
                return detailRequests === 1
                    ? Promise.resolve(jsonResponse({code: 'STORAGE_ERROR', message: 'report store down'}, 500))
                    : Promise.resolve(jsonResponse({
                        uuid: methodId, methodName: 'compute', signature: 'com.demo.Alpha',
                        returnTypeName: 'int', paramTypeNames: ['int', 'String'],
                        compilationTimelineEntries: [],
                    }));
            }
            return Promise.resolve(jsonResponse(populatedReport));
        });
        renderSection();
        fireEvent.click((await screen.findByText('compute')).closest('td')!);

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('report store down (HTTP 500)');
        fireEvent.click(within(alert).getByRole('button', {name: 'Retry'}));

        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();
        expect(detailRequests).toBe(2);
    });

    it('explains when a report contains no compilation attempts', async () => {
        mockSessionEndpoints(() => jsonResponse(seedReport([], {
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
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
            if (String(input).includes('/methods-packages')) {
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

    it('reports package-endpoint failures through the methods boundary', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            if (String(input).includes('/methods-packages')) {
                return Promise.resolve(jsonResponse({code: 'SESSION_NOT_FOUND', message: 'gone'}, 404));
            }
            return Promise.resolve(jsonResponse(populatedReport));
        });
        renderSection();

        expect(await screen.findByText('Session not found.')).not.toBeNull();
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
     * Simulates the server contract: `/methods-packages` always reports the
     * unfiltered session packages; `/methods` filters its rows by the
     * comma-separated `packageFilter` tokens (OR, boundary-aware prefix) and
     * the `search` word (case-insensitive contains over name and class), and
     * keeps the report-level counters global while reporting the
     * package-filtered pool separately.
     */
    function mockPackageServer(): void {
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) {
                return Promise.resolve(jsonResponse({
                    alpha: 1,
                    'alpha.one': 1,
                    beta: 1,
                    'beta.two': 1,
                    gamma: 1,
                    'gamma.three': 1,
                }));
            }

            const params = new URL(url).searchParams;
            const filter = params.get('packageFilter');
            const tokens = filter ? filter.split(',').map(token => token.trim()).filter(Boolean) : [];
            const word = (params.get('search') ?? '').trim().toLowerCase();

            const packageMatched = packageReport.methods.filter(method =>
                method.signature !== null
                && (tokens.length === 0
                    || tokens.some(token => method.signature!.startsWith(`${token}.`))));
            const matched = word
                ? packageMatched.filter(method =>
                    `${method.methodName} ${method.signature ?? ''}`.toLowerCase().includes(word))
                : packageMatched;

            const report: CompiledMethodsReport = {
                ...packageReport,
                methods: matched,
            };
            return Promise.resolve(jsonResponse(report));
        });
    }

    function requestedUrls(): string[] {
        return fetchMock.mock.calls.map(([input]) => decodeURIComponent(String(input)));
    }

    function lastMethodsRequest(): string {
        const urls = requestedUrls().filter(url => url.includes('/methods') && !url.includes('/methods-packages'));
        const last = urls[urls.length - 1];
        if (!last) throw new Error('no methods request recorded');
        return last;
    }

    function packageRequestCount(): number {
        return fetchMock.mock.calls.filter(([input]) => String(input).includes('/methods-packages')).length;
    }

    function methodsRequestCount(): number {
        return requestedUrls().filter(url => url.includes('/methods') && !url.includes('/methods-packages')).length;
    }

    function packageInput() {
        return screen.getByRole('combobox', {name: 'Search and filter by package'});
    }

    function searchCount(): string {
        const group = packageInput().closest('[data-slot=input-group]');
        if (!group) throw new Error('search input group not found');
        // The count is the field's last addon; the chips share the group, so the
        // whole-group text would mix chip names into the number.
        const addons = group.querySelectorAll('[data-slot=input-group-addon]');
        const count = addons[addons.length - 1];
        if (!count) throw new Error('count addon not found');
        return count.textContent ?? '';
    }

    afterEach(() => {
        cleanup();
    });

    it('narrows the table to the selected package and updates the visible count', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));

        // The loader refetch runs asynchronously; wait for the filtered table.
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());
        expect(screen.getByText('alphaWorker')).not.toBeNull();
        expect(screen.queryByText('gammaWorker')).toBeNull();
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one');
        // The counter compares the word against the chip-selected rows; with
        // no word typed the two are equal, so only the plain count shows.
        expect(searchCount()).toBe('1');
    });

    it('matches methods across several tokens (OR semantics) via the typed value', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput();
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
        // Let the first token's navigation settle before adding the second one.
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        // No suggestion is highlighted after typing, so Enter takes the exact package match.
        const typedInput = packageInput();
        fireEvent.change(typedInput, {target: {value: 'beta'}});
        fireEvent.keyDown(typedInput, {key: 'Enter'});

        // betaWorker returns once 'beta' joins the filter.
        await waitFor(() => expect(screen.getByText('betaWorker')).not.toBeNull());
        expect(screen.getByText('alphaWorker')).not.toBeNull();
        expect(screen.queryByText('gammaWorker')).toBeNull();
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one,beta');
        expect(searchCount()).toBe('2');
    });

    it('shows the chosen chip before the filtered fetch resolves', async () => {
        let resolveFiltered: (response: Response) => void = () => {
        };
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) {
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
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));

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
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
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
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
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
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Clear filters'}));

        expect(await screen.findByText('betaWorker')).not.toBeNull();
        expect(screen.getByText('gammaWorker')).not.toBeNull();
        expect(lastMethodsRequest()).not.toContain('packageFilter');
        expect(searchCount()).toBe('3');
        expect(screen.queryByRole('button', {name: 'Clear filters'})).toBeNull();
    });

    it('empties the word and the chips with one clear action', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput() as HTMLInputElement;
        // The dropdown opens on a field click too; typing narrows it by prefix.
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        fireEvent.change(input, {target: {value: 'alphaWorker'}});
        fireEvent.click(screen.getByRole('button', {name: 'Clear filters'}));

        // The one cross removes the search word and the package chips together;
        // both ride the clear navigation, so wait for it to flush.
        await waitFor(() => expect(input.value).toBe(''));
        await waitFor(() => expect(screen.queryByRole('button', {name: 'Remove package alpha.one'})).toBeNull());
        expect(await screen.findByText('betaWorker')).not.toBeNull();
        expect(screen.getByText('gammaWorker')).not.toBeNull();
        expect(lastMethodsRequest()).not.toContain('packageFilter');
        expect(lastMethodsRequest()).not.toContain('search=');
    });

    it('keeps typing local until the debounce settles, then refetches only the methods endpoint', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');
        await waitFor(() => expect(packageRequestCount()).toBe(1));

        vi.useFakeTimers();
        try {
            fireEvent.change(packageInput(), {target: {value: 'alpha'}});
            // Typing alone must not navigate.
            expect(lastMethodsRequest()).not.toContain('search=');
            expect(packageRequestCount()).toBe(1);
            act(() => {
                vi.advanceTimersByTime(300);
            });
        } finally {
            // A failed assertion here must not leak fake timers into the
            // following tests.
            vi.useRealTimers();
        }

        await waitFor(() => expect(lastMethodsRequest()).toContain('search=alpha'), {timeout: 3000});
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull(), {timeout: 3000});
        expect(screen.getByText('alphaWorker')).not.toBeNull();
        expect(screen.queryByText('gammaWorker')).toBeNull();
        // The packages endpoint is independent of the search word.
        expect(packageRequestCount()).toBe(1);
        expect(searchCount()).toBe('1');
    });

    it('applies the search text immediately on Enter when no package matches', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput() as HTMLInputElement;
        fireEvent.change(input, {target: {value: 'alphaWorker'}});
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(await screen.findByText('alphaWorker')).not.toBeNull();
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull(), {timeout: 3000});
        expect(lastMethodsRequest()).toContain('search=alphaWorker');
    });

    it('shows the empty state when the applied search matches nothing', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput() as HTMLInputElement;
        fireEvent.change(input, {target: {value: 'zzz'}});
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(await screen.findByText('No methods match the current search and filters.', {}, {timeout: 3000}))
            .not.toBeNull();
        expect(lastMethodsRequest()).toContain('search=zzz');
    });

    it('restores the applied search on browser back and forward', async () => {
        mockPackageServer();
        const router = renderSection();
        await screen.findByText('alphaWorker');

        vi.useFakeTimers();
        try {
            fireEvent.change(packageInput(), {target: {value: 'gamma'}});
            act(() => {
                vi.advanceTimersByTime(300);
            });
        } finally {
            vi.useRealTimers();
        }

        await waitFor(() => expect(lastMethodsRequest()).toContain('search=gamma'), {timeout: 3000});
        await waitFor(() => expect(screen.queryByText('alphaWorker')).toBeNull(), {timeout: 3000});

        // Back drops the applied word from the URL and the field together.
        act(() => {
            router.navigate(-1);
        });
        expect(await screen.findByText('alphaWorker')).not.toBeNull();
        expect((packageInput() as HTMLInputElement).value).toBe('');

        // Forward reapplies it from the URL.
        act(() => {
            router.navigate(1);
        });
        await waitFor(() => expect((packageInput() as HTMLInputElement).value).toBe('gamma'), {timeout: 3000});
        expect(lastMethodsRequest()).toContain('search=gamma');
        await waitFor(() => expect(screen.queryByText('alphaWorker')).toBeNull(), {timeout: 3000});
        expect(screen.getByText('gammaWorker')).not.toBeNull();
    });

    it('clears the draft and cancels the pending search when a package is selected', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput() as HTMLInputElement;
        fireEvent.click(input);
        await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}); // packages ready, dropdown open

        vi.useFakeTimers();
        try {
            fireEvent.change(input, {target: {value: 'alpha'}});
            fireEvent.click(screen.getByRole('option', {name: 'alpha.one1'}));
            expect(input.value).toBe('');
            act(() => {
                vi.advanceTimersByTime(300);
            });
        } finally {
            vi.useRealTimers();
        }

        await waitFor(() => expect(lastMethodsRequest()).toContain('packageFilter=alpha.one'), {timeout: 3000});
        // The typed word was a package search, not a table search.
        expect(lastMethodsRequest()).not.toContain('search=');
        expect(screen.getByText('alphaWorker')).not.toBeNull();
    });

    it('removes the last token with Backspace on an empty field', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput() as HTMLInputElement;
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
        await waitFor(() => expect(lastMethodsRequest()).toContain('packageFilter=alpha.one'));

        fireEvent.change(input, {target: {value: 'beta'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        await waitFor(() => expect(lastMethodsRequest()).toContain('packageFilter=alpha.one,beta'));

        fireEvent.keyDown(input, {key: 'Backspace'});
        // 'packageFilter=alpha.one' is a substring of the two-token request, so
        // wait on the request losing 'beta' before asserting the final URL.
        await waitFor(() => expect(lastMethodsRequest()).not.toContain('beta'), {timeout: 3000});
        expect(lastMethodsRequest()).toContain('packageFilter=alpha.one');
        expect(screen.queryByRole('button', {name: 'Remove package beta'})).toBeNull();
        expect(screen.getByRole('button', {name: 'Remove package alpha.one'})).not.toBeNull();
    });

    it('fetches the package options once while filters keep changing', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');
        await waitFor(() => expect(packageRequestCount()).toBe(1));

        const input = packageInput();
        fireEvent.click(input);
        // Options arrive asynchronously with the packages fetch (the click opens
        // the dropdown with a loading row until then); barrier on the first one.
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
        await waitFor(() => expect(lastMethodsRequest()).toContain('packageFilter=alpha.one'), {timeout: 3000});
        expect(packageRequestCount()).toBe(1);

        fireEvent.click(screen.getByRole('button', {name: 'Remove package alpha.one'}));
        await waitFor(() => expect(lastMethodsRequest()).not.toContain('packageFilter'), {timeout: 3000});
        expect(packageRequestCount()).toBe(1);
    });

    it('does not refetch package options when the methods route revalidates', async () => {
        mockPackageServer();
        const router = renderSection();
        await screen.findByText('alphaWorker');
        await waitFor(() => expect(packageRequestCount()).toBe(1));
        const methodsBefore = methodsRequestCount();

        await act(async () => {
            await router.revalidate();
        });

        await waitFor(() => expect(methodsRequestCount()).toBeGreaterThan(methodsBefore));
        expect(packageRequestCount()).toBe(1);
    });

    it('retries the package options after a package-endpoint failure', async () => {
        let packageRequests = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            if (String(input).includes('/methods-packages')) {
                packageRequests += 1;
                return Promise.resolve(packageRequests === 1
                    ? jsonResponse({code: 'STORAGE_ERROR', message: 'store down'}, 500)
                    : jsonResponse({alpha: 1}));
            }
            return Promise.resolve(jsonResponse(populatedReport));
        });
        renderSection();

        const alert = await screen.findByRole('alert');
        fireEvent.click(within(alert).getByRole('button', {name: 'Retry'}));

        fireEvent.click(await screen.findByRole('combobox', {name: 'Search and filter by package'}));
        expect(await screen.findByRole('option', {name: 'alpha1'})).not.toBeNull();
        expect(packageRequests).toBe(2);
    });

    it('refetches package options when the workspace and session change', async () => {
        mockPackageServer();
        const router = renderSection();
        await screen.findByText('alphaWorker');
        expect(packageRequestCount()).toBe(1);

        await act(async () => {
            await router.navigate('/workspaces/ws-2/sessions/sess-2/methods');
        });

        await waitFor(() => expect(requestedUrls().some(url =>
            url.includes('/workspaces/ws-2/sessions/sess-2/methods-packages'))).toBe(true));
        expect(packageRequestCount()).toBe(2);
    });

    it('cancels a pending search debounce when a package chip is removed', async () => {
        mockPackageServer();
        renderSection();
        await screen.findByText('alphaWorker');

        const input = packageInput() as HTMLInputElement;
        fireEvent.click(input);
        fireEvent.click(await screen.findByRole('option', {name: 'alpha.one1'}, {timeout: 3000}));
        await waitFor(() => expect(screen.queryByText('betaWorker')).toBeNull());

        vi.useFakeTimers();
        try {
            fireEvent.change(input, {target: {value: 'gamma'}});
            fireEvent.click(screen.getByRole('button', {name: 'Remove package alpha.one'}));
            expect(input.value).toBe('');
            act(() => {
                vi.advanceTimersByTime(300);
            });
        } finally {
            vi.useRealTimers();
        }

        await waitFor(() => expect(lastMethodsRequest()).not.toContain('packageFilter'), {timeout: 3000});
        expect(lastMethodsRequest()).not.toContain('search=');
        expect(input.value).toBe('');
        expect(await screen.findByText('betaWorker')).not.toBeNull();
    });

    it('caps the package suggestions when the session exposes many packages', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            if (String(input).includes('/methods-packages')) {
                const counts: Record<string, number> = {};
                for (let index = 0; index < 60; index += 1) {
                    counts[`pkg.${String(index).padStart(3, '0')}.app`] = index + 1;
                }
                return Promise.resolve(jsonResponse(counts));
            }
            return Promise.resolve(jsonResponse(packageReport));
        });
        renderSection();
        await screen.findByText('alphaWorker');

        fireEvent.click(packageInput());

        // The options arrive with the packages fetch; the cap holds once they do.
        const options = await screen.findAllByRole('option', {}, {timeout: 3000});
        expect(options).toHaveLength(50);
        expect(screen.getByText('60 matching')).not.toBeNull();
        expect(screen.getByText('Showing the first 50 of 60 matching packages. Keep typing to narrow the list.'))
            .not.toBeNull();
    });

    it('counts the table rows, not the emitted-only compiledMemberCount', async () => {
        // A queued-only compilation is listed in the table but is NOT counted
        // by compiledMemberCount; the field counter must not use it as its
        // total, or the ratio goes impossible ("4 / 3").
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.includes('/methods-packages')) {
                return Promise.resolve(jsonResponse({}));
            }
            const queuedOnly = seedMethod({
                signature: 'delta.four.Queued', methodName: 'queuedOnly',
                compileId: '9', lastCompiler: null, lastLevel: null,
            });
            return Promise.resolve(jsonResponse(seedReport(
                [...packageReport.methods, queuedOnly],
                {compiledMemberCount: 3},
            )));
        });
        renderSection();
        await screen.findByText('alphaWorker');

        expect(screen.getByText('queuedOnly')).not.toBeNull();
        expect(searchCount()).toBe('4');
    });
});
