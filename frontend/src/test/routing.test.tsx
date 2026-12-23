import {act, cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import type {RouteObject} from 'react-router';
import {createBrowserRouter, createMemoryRouter, Outlet, RouterProvider, useLocation, useNavigate,} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {appRoutes} from '../app/router.tsx';
import type {
    CompiledMethod,
    CompiledMethodsReport,
    CompiledMethodsStatistics,
    ParserInfo,
    Session,
    SessionParseInfo,
    SessionSummary,
    WorkspaceSummary
} from "@/lib/api/types.ts";

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

const alpha: WorkspaceSummary = {
    id: 'ws-1',
    name: 'alpha',
    description: 'first workspace',
    createdAt: '2026-10-06T10:00:00Z',
    sessionCount: 2,
};

const beta: WorkspaceSummary = {
    id: 'ws-2',
    name: 'beta',
    description: 'second workspace',
    createdAt: '2026-10-06T11:00:00Z',
    sessionCount: 1,
};

function seedSession(overrides: Partial<SessionSummary> = {}): SessionSummary {
    return {
        id: 'sess-1',
        name: 'session-one',
        state: 'DONE',
        status: 'OK',
        ...overrides,
    };
}

const alphaSession = seedSession();
const betaSession = seedSession({id: 'sess-2', name: 'session-two'});

function seedCreatedSession(overrides: Partial<Session> = {}): Session {
    return {
        id: 'sess-new',
        name: 'fresh-run',
        workspaceId: 'ws-1',
        state: 'DONE',
        status: 'OK',
        createdAt: '2026-10-06T12:00:00Z',
        reportSize: 4096,
        done: true,
        ...overrides,
    };
}

function defaultFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
    const url = new URL(String(input), 'http://localhost').pathname;
    if (url.endsWith('/api/workspaces') && init?.method === 'POST') {
        return Promise.resolve(jsonResponse({
            id: 'ws-1',
            name: 'alpha-recreated',
            description: null,
            createdAt: '2026-10-06T13:00:00Z',
            sessionCount: 0,
        }, 201));
    }
    if (url.endsWith('/api/workspaces')) {
        return Promise.resolve(jsonResponse([alpha, beta]));
    }
    if (url.endsWith('/api/workspaces/ws-1/sessions') && init?.method === 'POST') {
        return Promise.resolve(jsonResponse(seedCreatedSession(), 201));
    }
    if (url.endsWith('/api/workspaces/ws-1/sessions')) {
        return Promise.resolve(jsonResponse({workspaceName: 'alpha', sessions: [alphaSession]}));
    }
    if (url.endsWith('/api/workspaces/ws-2/sessions')) {
        return Promise.resolve(jsonResponse({workspaceName: 'beta', sessions: [betaSession]}));
    }
    if (url.endsWith('/workspaces/ws-1/sessions/sess-1/methods/method-1')) {
        return Promise.resolve(jsonResponse({
            methodId: 'method-1',
            methodName: 'run',
            signature: 'example.Foo',
            returnTypeName: 'void',
            paramTypeNames: ['int'],
            modifiers: null,
            constructor: false,
            bytecodeSizeBytes: null,
            bytecodeInstructionCount: null,
            exceptionHandlerCount: null,
            lineTableEntryCount: null,
            firstSourceLine: null,
            lastSourceLine: null,
            compilationTimelineEntries: [{
                compileId: '1', failureReason: null, taskFailed: false, stale: false, emitted: true,
                queued: {
                    attributes: {iicount: '100'}, stampMillis: 1000, level: 'LEVEL_4',
                },
                task: {
                    attributes: {bytes: '60', count: '100', backedge_count: '0'},
                    stampMillis: 1500, compiler: 'C2', level: 'LEVEL_4', compilationKind: 'OSR',
                },
                taskDone: {
                    attributes: {success: '1', nmsize: '1024'},
                },
                nmethod: {
                    attributes: {}, stampMillis: 2000, compiler: 'C2', level: 'LEVEL_4', compilationKind: 'OSR',
                },
            }, {
                compileId: '2',
                failureReason: 'class was not found',
                taskFailed: true,
                stale: true,
                emitted: false,
                queued: null,
                task: null,
                taskDone: null,
                nmethod: null,
            }],
        }));
    }
    if (url.endsWith('/workspaces/ws-1/sessions/sess-1/compilation-timeline')) {
        return Promise.resolve(jsonResponse([
            {
                type: 'QUEUE',
                timestampMillis: 100,
                compileId: '3',
                method: {
                    methodId: 'method-1',
                    methodName: 'work',
                    signature: null,
                    returnTypeName: null,
                    paramTypeNames: null
                },
                compiler: 'C2', compilationKind: 'OSR', level: 'LEVEL_4',
            },
            {
                type: 'NMETHOD',
                timestampMillis: 200,
                compileId: '3',
                method: {
                    methodId: 'method-1',
                    methodName: 'work',
                    signature: null,
                    returnTypeName: null,
                    paramTypeNames: null
                },
                compiler: 'C2', compilationKind: 'OSR', level: 'LEVEL_4',
            },
        ]));
    }
    if (url.includes('/workspaces/ws-1/sessions/sess-1/histogram/')) {
        return Promise.resolve(jsonResponse([
            {value: 1, count: 3},
            {value: 4, count: 1},
        ]));
    }
    if (url.endsWith('/workspaces/ws-1/sessions/sess-1/methods-packages')) {
        return Promise.resolve(jsonResponse({}));
    }
    if (url.endsWith('/workspaces/ws-1/sessions/sess-1/methods/statistics')) {
        return Promise.resolve(jsonResponse(seedMethodsStatistics()));
    }
    if (url.endsWith('/workspaces/ws-1/sessions/sess-1/methods')) {
        return Promise.resolve(jsonResponse(seedPagedMethodsReport()));
    }
    if (url.endsWith('/workspaces/ws-1/sessions/sess-1/parser-info')) {
        return Promise.resolve(jsonResponse(seedSessionParseInfo({
            sessionId: 'sess-1',
            sessionName: 'session-one',
        })));
    }
    if (url.endsWith('/workspaces/ws-2/sessions/sess-2/parser-info')) {
        return Promise.resolve(jsonResponse(seedSessionParseInfo({
            sessionId: 'sess-2',
            sessionName: 'session-two',
        })));
    }
    if (url.endsWith('/parser-info')) {
        // The workbench only calls parser-info; it reports unknown or foreign
        // sessions itself.
        return Promise.resolve(
            jsonResponse({code: 'SESSION_NOT_FOUND', message: 'session not found'}, 404),
        );
    }
    return Promise.resolve(
        jsonResponse({code: 'WORKSPACE_NOT_FOUND', message: 'workspace not found'}, 404),
    );
}

function seedParserInfo(overrides: Partial<ParserInfo> = {}): ParserInfo {
    return {
        logFile: 'hotspot.log',
        mainClass: 'com.observe.demo.Test',
        vmVersion: '17.0.20.1+10-LTS',
        parserName: 'JITWatch',
        parserVersion: '1.7.0',
        logFormat: 'HotSpot LogCompilation',
        jdkMajorVersion: 21,
        baseTimestamp: 1_700_000_000_000,
        parseCompleted: true,
        headerLines: 3,
        classLoaderLines: 2,
        compilationLines: 10,
        assemblyLines: 40,
        totalClassifiedLines: 55,
        loggedClassLocations: ['/app/classes'],
        configuredClassLocations: [],
        configuredSourceLocations: [],
        configurationWarnings: [],
        modelClasses: ['example.Foo'],
        hasParseError: false,
        hiddenClassWarningNeeded: false,
        hiddenClassWarning: null,
        parseErrors: [],
        parserWarnings: [],
        parserMessages: [],
        ...overrides,
    };
}

function seedSessionParseInfo(overrides: Partial<SessionParseInfo> = {}): SessionParseInfo {
    return {
        sessionId: 'sess-1',
        state: 'DONE',
        status: 'OK',
        sessionName: 'session-one',
        parserInfo: seedParserInfo(),
        ...overrides,
    };
}

/** Minimal methods report for the Compiled Methods section. */
function seedMethodsReport(): CompiledMethodsReport {
    const method: CompiledMethod = {
        methodId: 'method-1',
        compileId: '1',
        methodName: 'run',
        signature: 'example.Foo',
        returnTypeName: 'void',
        paramTypeNames: ['int'],
        lastCompiler: 'C2',
        lastCompilationKind: null,
        lastLevel: 'LEVEL_4',
        iicount: null,
        nativeSize: 1024,
        totalCompiles: 1,
        compilerCounts: [{compiler: 'C2', compilationKind: null}],
        queuedMillis: 1000,
        compileStartMillis: 1500,
        methodEmitMillis: 2000,
    };
    return {
        methods: [method],
    };
}

function seedMethodsStatistics(): CompiledMethodsStatistics {
    return {
        compiledMemberCount: 1,
        compilationCount: 1,
        emittedCount: 1,
        failedCount: 0,
        staleCount: 0,
        compilersCount: {C2: 1},
        compilationKindsCount: {},
        levelsCount: {LEVEL_4: 1},
        nativeBytesKnown: 1024,
    };
}

function seedPagedMethodsReport() {
    const report = seedMethodsReport();
    return {
        data: report,
        pagination: {
            limit: 10,
            offset: 0,
            total: report.methods.length,
            totalPages: 1,
            hasNext: false,
            hasPrevious: false,
        },
    };
}

function LocationProbe() {
    const location = useLocation();
    return <output data-testid="pathname">{location.pathname}</output>;
}

function HistoryControls() {
    const navigate = useNavigate();
    return (
        <div>
            <button type="button" onClick={() => navigate(-1)}>history back</button>
            <button type="button" onClick={() => navigate(1)}>history forward</button>
        </div>
    );
}

function NavigateButton({to, label}: { to: string; label: string }) {
    const navigate = useNavigate();
    return <button type="button" onClick={() => navigate(to)}>{label}</button>;
}

/** Test-only layout inserted under the root frame: probes location and navigation. */
function ProbeLayout() {
    return (
        <>
            <LocationProbe/>
            <HistoryControls/>
            <NavigateButton to="/does-not-exist" label="leave collection"/>
            <NavigateButton to="/workspaces/ws-2/sessions/sess-1" label="open other workspace session"/>
            <NavigateButton to="/workspaces/ws-2/sessions/sess-2" label="open other session"/>
            <Outlet/>
        </>
    );
}

function routesWithProbe(): RouteObject[] {
    const routes = appRoutes();
    const frame = routes[0].children![0];
    frame.children = [{Component: ProbeLayout, children: frame.children}];
    return routes;
}

function renderRoute(path: string) {
    const router = createMemoryRouter(routesWithProbe(), {initialEntries: [path]});
    render(<RouterProvider router={router}/>);
    return router;
}

function currentPath(): string {
    return screen.getByTestId('pathname').textContent ?? '';
}

function requestsFor(path: string): number {
    return fetchMock.mock.calls.filter(([url]) => String(url).split('?')[0].endsWith(path)).length;
}

function openWorkspace(index: number) {
    // Workspace navigation is the row's click affordance; the name is plain text.
    fireEvent.click(screen.getAllByText(/^(alpha|beta)$/)[index]);
}

function clickBreadcrumb() {
    fireEvent.click(
        within(screen.getByRole('navigation', {name: 'breadcrumb'})).getByRole('link', {name: /workspaces/i}),
    );
}

beforeEach(() => {
    fetchMock.mockImplementation(defaultFetch);
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
    window.history.replaceState(null, '', '/');
});

describe('routes', () => {
    it('redirects / to /workspaces', async () => {
        renderRoute('/');

        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(screen.getByText('beta')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces');
    });

    it('renders a single current breadcrumb on the workspace list', async () => {
        renderRoute('/workspaces');

        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(screen.getByRole('textbox', {name: 'Filter workspaces'})).not.toBeNull();

        // Static label from the route handle; the current page is plain text.
        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        const crumbs = within(navigation).getAllByRole('listitem');
        expect(crumbs.map((item) => item.textContent)).toEqual(['WORKSPACES']);
        expect(navigation.querySelector('a')).toBeNull();
        expect(within(navigation).getByText('WORKSPACES').getAttribute('aria-current')).toBe('page');
    });

    it('aborts collection loading on route exit and starts fresh on re-entry', async () => {
        let firstResolve!: (response: Response) => void;
        let secondResolve!: (response: Response) => void;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/api/workspaces')) {
                const requestIndex = fetchMock.mock.calls.filter(([url]) =>
                    String(url).endsWith('/api/workspaces'),
                ).length;
                const signal = init?.signal as AbortSignal | undefined;
                // Like real fetch, the request rejects when its signal aborts.
                return new Promise<Response>((resolve, reject) => {
                    const onAbort = () => reject(new DOMException('Aborted', 'AbortError'));
                    signal?.addEventListener('abort', onAbort, {once: true});
                    const settle = (response: Response) => {
                        signal?.removeEventListener('abort', onAbort);
                        resolve(response);
                    };
                    if (requestIndex === 1) {
                        firstResolve = settle;
                    } else {
                        secondResolve = settle;
                    }
                });
            }
            return defaultFetch(input);
        });

        // The shell fallback replaces the tree while the first collection load
        // is pending, so the navigation probe is driven from the not-found
        // page, which stays mounted during loader navigations.
        renderRoute('/does-not-exist');
        expect(await screen.findByText('Page not found.')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Back to Workspaces'}));
        await waitFor(() => expect(requestsFor('/api/workspaces')).toBe(1));
        const firstSignal = (fetchMock.mock.calls[0][1] as RequestInit).signal as AbortSignal;
        expect(screen.getByText('Page not found.')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'leave collection'}));
        expect(await screen.findByText('Page not found.')).not.toBeNull();
        expect(firstSignal.aborted).toBe(true);

        fireEvent.click(screen.getByRole('button', {name: 'Back to Workspaces'}));
        await waitFor(() => expect(requestsFor('/api/workspaces')).toBe(2));
        const secondSignal = (fetchMock.mock.calls[1][1] as RequestInit).signal as AbortSignal;
        expect(secondSignal.aborted).toBe(false);

        await act(async () => {
            secondResolve(jsonResponse([alpha]));
        });
        expect(await screen.findByText('alpha')).not.toBeNull();

        // The aborted first request cannot overwrite the fresh collection.
        await act(async () => {
            firstResolve(jsonResponse([beta]));
        });
        expect(screen.queryByText('beta')).toBeNull();
    });

    it('navigates to the workspace sessions URL when a workspace is opened', async () => {
        renderRoute('/workspaces');
        await screen.findByText('alpha');

        openWorkspace(0);

        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions');
        expect(
            within(screen.getByRole('navigation', {name: 'breadcrumb'})).getByText('alpha'),
        ).not.toBeNull();

        // The session list is state/status only: no "Loaded At" column.
        const table = screen.getByRole('table', {name: 'Sessions'});
        for (const heading of ['Name', 'State', 'Status', 'Diagnostics', 'Actions']) {
            expect(within(table).getByText(heading)).not.toBeNull();
        }
        expect(within(table).queryByText('Loaded At')).toBeNull();
        expect(within(table).getByText('Clean compilation log parse.')).not.toBeNull();
    });

    it('loads a workspace sessions URL directly and resolves the workspace name after a fresh load', async () => {
        renderRoute('/workspaces/ws-2/sessions');

        expect(await screen.findByText('session-two')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-2/sessions');
        // The workspace name comes from the session list's workspaceName —
        // no workspace-collection request is made on nested routes.
        expect(requestsFor('/api/workspaces')).toBe(0);
        expect(
            fetchMock.mock.calls.some(([url]) => String(url).endsWith('/workspaces/ws-2/sessions')),
        ).toBe(true);
        expect(
            await within(screen.getByRole('navigation', {name: 'breadcrumb'})).findByText('beta'),
        ).not.toBeNull();
    });

    it('refetches sessions on each page entry and the collection on list-page entries', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        expect(requestsFor('/api/workspaces')).toBe(0);

        clickBreadcrumb();
        await waitFor(() => expect(currentPath()).toBe('/workspaces'));
        openWorkspace(0);
        await screen.findByText('session-one');

        // Every page entry reloads its loaders: the sessions list is fetched
        // fresh (the layout and index loaders share one deduplicated request),
        // and only the /workspaces list page fetches the collection.
        await waitFor(() =>
            expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(2),
        );
        expect(requestsFor('/api/workspaces')).toBe(1);
    });

    it('navigates back to the workspace list from the breadcrumb', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        clickBreadcrumb();

        await waitFor(() => expect(currentPath()).toBe('/workspaces'));
        expect(await screen.findByText('alpha')).not.toBeNull();
    });

    it('supports browser-style back and forward navigation', async () => {
        renderRoute('/workspaces');
        await screen.findByText('alpha');
        openWorkspace(0);
        await screen.findByText('session-one');

        fireEvent.click(screen.getByRole('button', {name: 'history back'}));
        await waitFor(() => expect(currentPath()).toBe('/workspaces'));
        expect(await screen.findByText('alpha')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'history forward'}));
        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions');
    });

    it.each([
        '/workspaces/10feb23f-7c0f-4ab3-8649-ab976054a6f7',
        '/invalid-path',
        '/workspaces/123/invalid',
        '/workspaces/123/sessions/456/invalid',
    ])('renders the not-found page for invalid URL %s', async (path) => {
        renderRoute(path);

        expect(await screen.findByText('Page not found.')).not.toBeNull();
        expect(currentPath()).toBe(path);
        expect(requestsFor('/api/workspaces')).toBe(0);
        // Routes without breadcrumb metadata add no crumb.
        expect(screen.queryByRole('navigation', {name: 'breadcrumb'})).toBeNull();
    });

    it('returns to the workspace list from the not-found page', async () => {
        renderRoute('/workspaces/ws-1');

        expect(await screen.findByText('Page not found.')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1');

        fireEvent.click(screen.getByRole('button', {name: 'Back to Workspaces'}));
        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces');
    });

    it('reports workspaces loader failures in the route boundary and retries them', async () => {
        let workspacesRequests = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/api/workspaces') && !init?.method) {
                workspacesRequests += 1;
                return workspacesRequests === 1
                    ? Promise.resolve(jsonResponse({code: 'STORAGE_ERROR', message: 'database unavailable'}, 500))
                    : Promise.resolve(jsonResponse([alpha, beta]));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces');

        // The loader error propagates to the dedicated route boundary.
        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('Failed to load workspaces');
        expect(alert.textContent).toContain('database unavailable (HTTP 500)');
        // The workspaces page is the root of the feature: no Back action.
        expect(within(alert).queryByRole('button', {name: /Back to Workspaces/i})).toBeNull();

        // Retry revalidates the route loader and recovers the page.
        fireEvent.click(within(alert).getByRole('button', {name: 'Retry'}));
        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(workspacesRequests).toBe(2);
    });

    it('renders the not-found state for an unknown workspace on a direct URL', async () => {
        // A well-formed but unknown id: the real backend answers 200 with a
        // null workspaceName (a malformed id would be a 400).
        const missingId = 'ffffffff-ffff-ffff-ffff-ffffffffffff';
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith(`/api/workspaces/${missingId}/sessions`) && init?.method !== 'POST') {
                return Promise.resolve(jsonResponse({workspaceName: null, sessions: []}));
            }
            return defaultFetch(input, init);
        });

        renderRoute(`/workspaces/${missingId}/sessions`);

        // While the list is loading the content is held back; a null
        // workspaceName ends in the not-found state instead of rendering.
        expect(await screen.findByText('Workspace not found.')).not.toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
        // The workspace-context and session-list loaders share one
        // deduplicated request, and no collection request is made.
        expect(requestsFor(`/api/workspaces/${missingId}/sessions`)).toBe(1);
        expect(requestsFor('/api/workspaces')).toBe(0);

        fireEvent.click(screen.getByRole('button', {name: /Back to Workspaces/i}));
        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces');
    });

    it('recovers from a failed sessions request through Retry', async () => {
        let sessionsRequests = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/api/workspaces/ws-2/sessions') && init?.method !== 'POST') {
                sessionsRequests += 1;
                if (sessionsRequests === 1) {
                    return Promise.reject(new TypeError('connection refused'));
                }
                return Promise.resolve(jsonResponse({workspaceName: 'beta', sessions: [betaSession]}));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-2/sessions');

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('Failed to load sessions');

        fireEvent.click(within(alert).getByRole('button', {name: /Retry/i}));

        expect(await screen.findByText('session-two')).not.toBeNull();
        expect(
            await within(screen.getByRole('navigation', {name: 'breadcrumb'})).findByText('beta'),
        ).not.toBeNull();
        // Retry revalidates the active loaders, which share one request.
        expect(sessionsRequests).toBe(2);
        expect(requestsFor('/api/workspaces')).toBe(0);
    });

    it('hides retry for a malformed workspace id on the session layout', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/api/workspaces/not-a-uuid/sessions') && init?.method !== 'POST') {
                return Promise.resolve(
                    jsonResponse({code: 'INVALID_REQUEST', message: 'id has wrong format'}, 400),
                );
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/not-a-uuid/sessions');

        // A malformed URL cannot fix itself, so like the session boundary the
        // layout boundary treats INVALID_REQUEST as non-retryable.
        const alert = await screen.findByRole('alert');
        expect(within(alert).getByText('Failed to load sessions')).not.toBeNull();
        expect(within(alert).getByText('id has wrong format (HTTP 400)')).not.toBeNull();
        expect(within(alert).queryByRole('button', {name: 'Retry'})).toBeNull();
        expect(within(alert).getByRole('button', {name: /Back to Workspaces/i})).not.toBeNull();
    });

    it('does not show sessions from a previously viewed workspace', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        clickBreadcrumb();
        await screen.findByText('beta');
        openWorkspace(1);

        expect(await screen.findByText('session-two')).not.toBeNull();
        expect(screen.queryByText('session-one')).toBeNull();
        expect(within(screen.getByRole('navigation', {name: 'breadcrumb'})).getByText(/beta/)).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-2/sessions');
    });

    it('drops cached sessions when a workspace is deleted', async () => {
        let sessionsRequests = 0;
        let workspaceDeleted = false;
        let workspaceRecreated = false;
        let resolveRecreatedSessions!: (response: Response) => void;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/api/workspaces/ws-1') && init?.method === 'DELETE') {
                workspaceDeleted = true;
                return Promise.resolve(new Response(null, {status: 204}));
            }
            if (url.endsWith('/api/workspaces') && init?.method === 'POST') {
                workspaceRecreated = true;
                return defaultFetch(input, init);
            }
            if (url.endsWith('/api/workspaces') && !init?.method) {
                // Collection reads reflect the mutations through revalidation.
                if (workspaceDeleted && workspaceRecreated) {
                    return Promise.resolve(jsonResponse([
                        {
                            id: 'ws-1',
                            name: 'alpha-recreated',
                            description: null,
                            createdAt: '2026-10-06T13:00:00Z',
                            sessionCount: 0,
                        },
                        beta,
                    ]));
                }
                if (workspaceDeleted) {
                    return Promise.resolve(jsonResponse([beta]));
                }
                return Promise.resolve(jsonResponse([alpha, beta]));
            }
            if (url.endsWith('/api/workspaces/ws-1/sessions') && !init?.method) {
                sessionsRequests += 1;
                if (sessionsRequests === 1) {
                    return Promise.resolve(jsonResponse({workspaceName: 'alpha', sessions: [alphaSession]}));
                }
                return new Promise<Response>((resolve) => {
                    resolveRecreatedSessions = resolve;
                });
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        clickBreadcrumb();
        await waitFor(() => expect(currentPath()).toBe('/workspaces'));

        fireEvent.click(screen.getAllByRole('button', {name: 'Delete Workspace'})[0]);
        const deleteDialog = await screen.findByRole('dialog', {name: 'Delete Workspace'});
        fireEvent.click(
            within(deleteDialog).getByRole('button', {name: 'Delete Workspace'}),
        );
        await waitFor(() =>
            expect(within(screen.getByRole('table')).queryByText('alpha')).toBeNull(),
        );

        fireEvent.click(screen.getByRole('button', {name: /Create Workspace/i}));
        const createDialog = await screen.findByRole('dialog', {name: 'Create New Workspace'});
        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'alpha-recreated'},
        });
        fireEvent.click(
            within(createDialog).getByRole('button', {name: /Create Workspace/i}),
        );
        await waitFor(() =>
            expect(screen.getAllByRole('row', {name: /alpha|beta/})).toHaveLength(2),
        );

        fireEvent.click(screen.getAllByRole('row', {name: /alpha|beta/})[0]);

        // Entering the recreated workspace loads a fresh session list; the
        // deleted workspace's list never reappears.
        await waitFor(() =>
            expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(2),
        );
        expect(screen.queryByText('session-one')).toBeNull();

        resolveRecreatedSessions(jsonResponse({workspaceName: 'alpha-recreated', sessions: []}));
        expect(await screen.findByText('No sessions yet')).not.toBeNull();
        expect(screen.queryByText('session-one')).toBeNull();
    });

    it('loads session details from a direct nested URL', async () => {
        renderRoute('/workspaces/ws-2/sessions/sess-2');

        // The workbench header metadata rides on the parser-info response, so
        // it resolves even on a fresh page load without any list cache.
        expect(await screen.findByRole('heading', {name: 'session-two'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-2/sessions/sess-2');

        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        expect(await within(navigation).findByText('beta')).not.toBeNull();
        expect(await within(navigation).findByText('session-two')).not.toBeNull();
        // No collection request: the workspace name rides on the session list.
        expect(requestsFor('/api/workspaces')).toBe(0);
        // The workspace-context loader resolves the name from one list request.
        expect(requestsFor('/api/workspaces/ws-2/sessions')).toBe(1);
        expect(
            fetchMock.mock.calls.some(([url]) => String(url).endsWith('/parser-info')),
        ).toBe(true);
    });

    it('updates the breadcrumb session name when navigating between sessions', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1');
        // On a direct URL the breadcrumb bar appears once the workspace
        // collection has loaded.
        const navigation = await screen.findByRole('navigation', {name: 'breadcrumb'});
        expect(await within(navigation).findByText('session-one')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'open other session'}));

        expect(await screen.findByRole('heading', {name: 'session-two'})).not.toBeNull();
        const updatedNavigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        expect(await within(updatedNavigation).findByText('session-two')).not.toBeNull();
        expect(within(updatedNavigation).queryByText('session-one')).toBeNull();
    });

    it('navigates back to the sessions list from session details', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');
        fireEvent.click(screen.getByRole('link', {name: 'session-one'}));
        await screen.findByRole('heading', {name: 'session-one'});

        fireEvent.click(
            within(screen.getByRole('navigation', {name: 'breadcrumb'})).getByRole('link', {name: 'alpha'}),
        );

        expect(await screen.findByRole('table', {name: 'Sessions'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions');
        // Back on the list, the breadcrumb no longer carries a session name.
        expect(
            within(screen.getByRole('navigation', {name: 'breadcrumb'})).queryByText('session-one'),
        ).toBeNull();
        expect(
            within(screen.getByRole('navigation', {name: 'breadcrumb'})).getByText('alpha'),
        ).not.toBeNull();
    });

    it('renders the compiled-methods section from a direct URL', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1/methods');

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        const runName = screen.getByText('run');
        expect(runName.closest('td')?.textContent).toContain('void run(int)');
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1/methods');

        // Statistics load as session metadata; package options load lazily on
        // the first search-field interaction, not on page entry.
        expect(await screen.findByText('Compilation attempts')).not.toBeNull();
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods/statistics')).toBe(1);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods-packages')).toBe(0);
        const statisticsRequest = fetchMock.mock.calls.find(([url]) =>
            String(url).endsWith('/api/workspaces/ws-1/sessions/sess-1/methods/statistics'));
        expect(String(statisticsRequest?.[0])).not.toContain('?');

        // The analysis sidebar identifies the session and the section routes.
        const sidebar = screen.getByRole('complementary', {name: 'Session analysis'});
        expect(within(sidebar).getByText('session-one')).not.toBeNull();
        expect(within(sidebar).getByRole('link', {name: 'Overview'})).not.toBeNull();
        expect(
            fetchMock.mock.calls.some(([url]) =>
                String(url).endsWith('/api/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0')),
        ).toBe(true);
    });

    it('renders the compilation timeline section from a direct URL', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1/compilation-timeline');

        expect(await screen.findByRole('heading', {name: 'Compilation Timeline'})).not.toBeNull();
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/compilation-timeline')).toBe(1);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods')).toBe(0);

        const sidebar = screen.getByRole('complementary', {name: 'Session analysis'});
        expect(within(sidebar).getByRole('link', {name: 'Compilation Timeline'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1/compilation-timeline');
    });

    it('renders the histogram section from a direct URL', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1/histogram');

        expect(await screen.findByRole('heading', {name: 'Histogram'})).not.toBeNull();
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/histogram/compilation-times')).toBe(1);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods')).toBe(0);

        const sidebar = screen.getByRole('complementary', {name: 'Session analysis'});
        expect(within(sidebar).getByRole('link', {name: 'Histogram'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1/histogram');
    });

    it('derives the breadcrumb trail from the matched routes', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1/methods');

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();

        // One crumb per route with a handle, in hierarchy order. The workspace
        // and session labels come from their loader data.
        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        const crumbs = within(navigation).getAllByRole('listitem');
        expect(crumbs.map((item) => item.textContent)).toEqual([
            'WORKSPACES',
            'alpha',
            'session-one',
            'Compiled Methods',
        ]);

        // Ancestors link to the route pattern resolved with the URL params.
        expect(crumbs.slice(0, -1).map((item) => item.querySelector('a')?.getAttribute('href'))).toEqual([
            '/workspaces',
            '/workspaces/ws-1/sessions',
            '/workspaces/ws-1/sessions/sess-1',
        ]);

        // The current page is plain text, not a link.
        const current = within(crumbs[crumbs.length - 1]).getByText('Compiled Methods');
        expect(current.getAttribute('aria-current')).toBe('page');
        expect(current.closest('a')).toBeNull();
    });

    it('adds the opened method name as the final breadcrumb without reloading Methods data', async () => {
        const router = renderRoute('/workspaces/ws-1/sessions/sess-1/methods');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessionsRequests = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfoRequests = requestsFor('/api/workspaces/ws-1/sessions/sess-1/parser-info');
        const initialMethodsRequests = requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods');
        const initialStatisticsRequests = requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods/statistics');
        const initialPackageRequests = requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods-packages');
        expect(initialMethodsRequests).toBe(1);
        expect(initialStatisticsRequests).toBe(1);
        expect(initialPackageRequests).toBe(0);

        fireEvent.click((await screen.findByText('run')).closest('td')!);

        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();
        expect(router.state.location.pathname).toBe('/workspaces/ws-1/sessions/sess-1/methods/method-1');
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessionsRequests);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/parser-info')).toBe(initialParserInfoRequests);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods')).toBe(initialMethodsRequests);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods/statistics')).toBe(initialStatisticsRequests);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods-packages')).toBe(initialPackageRequests);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods/method-1')).toBe(1);
        const methodRequest = fetchMock.mock.calls.find(([url]) =>
            String(url).endsWith('/api/workspaces/ws-1/sessions/sess-1/methods/method-1'));
        expect((methodRequest?.[1] as RequestInit).signal).toBeInstanceOf(AbortSignal);
        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        await within(navigation).findByText('run');
        const crumbs = within(navigation).getAllByRole('listitem');
        expect(crumbs.map(item => item.textContent)).toEqual([
            'WORKSPACES',
            'alpha',
            'session-one',
            'Compiled Methods',
            'run',
        ]);
        expect(navigation.textContent).toContain('Compiled Methods/run');

        fireEvent.click(within(crumbs[3]).getByRole('link', {name: 'Compiled Methods'}));

        await screen.findByPlaceholderText('Search or filter by package...');
        await waitFor(() => expect(within(navigation).queryByText('run')).toBeNull());
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods')).toBe(initialMethodsRequests);
        // Returning from method details remounts the statistics panel, which
        // refetches the session statistics; the methods report itself is not reloaded.
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods/statistics'))
            .toBe(initialStatisticsRequests + 1);
        expect(requestsFor('/api/workspaces/ws-1/sessions/sess-1/methods-packages')).toBe(initialPackageRequests);

        fireEvent.click((await screen.findByText('run')).closest('td')!);
        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();
        fireEvent.click(within(screen.getByRole('complementary', {name: 'Session analysis'}))
            .getByRole('link', {name: 'Compiled Methods'}));

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        await waitFor(() => expect(within(navigation).queryByText('run')).toBeNull());
    });

    it('returns browser Back to the filtered methods URL', async () => {
        const methodsUrl = '/workspaces/ws-1/sessions/sess-1/methods?search=run';
        const router = renderRoute(methodsUrl);
        fireEvent.click((await screen.findByText('run')).closest('td')!);

        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();
        expect(router.state.location.pathname + router.state.location.search)
            .toBe('/workspaces/ws-1/sessions/sess-1/methods/method-1?search=run');

        fireEvent.click(screen.getByRole('button', {name: 'history back'}));

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        expect(router.state.location.pathname + router.state.location.search).toBe(methodsUrl);
        expect((screen.getByPlaceholderText('Search or filter by package...') as HTMLInputElement).value).toBe('run');
    });

    it('preserves filters when the methods breadcrumb returns from method details', async () => {
        const methodsUrl = '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=example';
        const router = renderRoute(methodsUrl);
        fireEvent.click((await screen.findByText('run')).closest('td')!);
        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();

        const crumb = within(screen.getByRole('navigation', {name: 'breadcrumb'}))
            .getByRole('link', {name: 'Compiled Methods'});
        expect(crumb.getAttribute('href')).toBe(methodsUrl);
        fireEvent.click(crumb);

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        expect(screen.getByText('example')).not.toBeNull();
        expect(router.state.location.pathname + router.state.location.search).toBe(methodsUrl);
    });

    it('drops the session crumb when the report is unavailable', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/parser-info')) {
                return Promise.resolve(jsonResponse({code: 'REPORT_READ_FAILED', message: 'not ready'}, 422));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1/methods');

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        expect(within(navigation).getByText('alpha')).not.toBeNull();
        expect(within(navigation).queryByText('session-one')).toBeNull();
        expect(within(navigation).getByText('Compiled Methods')).not.toBeNull();
    });

    it('switches between analysis sections through the sidebar', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1');
        await screen.findByRole('heading', {name: 'session-one'});

        fireEvent.click(within(screen.getByRole('complementary', {name: 'Session analysis'}))
            .getByRole('link', {name: 'Compiled Methods'}));

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1/methods');

        fireEvent.click(within(screen.getByRole('complementary', {name: 'Session analysis'}))
            .getByRole('link', {name: 'Overview'}));

        expect(await screen.findByRole('heading', {name: 'session-one'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1');
    });

    it('reports a methods loader failure in the section and retries it', async () => {
        let methodsRequests = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).split('?')[0].endsWith('/sessions/sess-1/methods')) {
                methodsRequests += 1;
                return Promise.resolve(
                    methodsRequests === 1
                        ? jsonResponse({code: 'INTERNAL_ERROR', message: 'methods exploded'}, 500)
                        : jsonResponse(seedPagedMethodsReport()),
                );
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1');
        await screen.findByRole('heading', {name: 'session-one'});
        fireEvent.click(within(screen.getByRole('complementary', {name: 'Session analysis'}))
            .getByRole('link', {name: 'Compiled Methods'}));

        // The methods boundary reports the methods request, not a parser-info
        // failure, and only replaces the section: the workbench shell stays.
        expect(await screen.findByText(/Failed to load compiled methods/)).not.toBeNull();
        expect(screen.getByText(/methods exploded \(HTTP 500\)/)).not.toBeNull();
        expect(screen.queryByText(/Failed to load parser info/)).toBeNull();
        expect(screen.getByRole('complementary', {name: 'Session analysis'})).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        expect(methodsRequests).toBe(2);
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1/methods');
    });

    it('returns to the overview from a methods loader failure', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).split('?')[0].endsWith('/sessions/sess-1/methods')) {
                return Promise.reject(new TypeError('connection refused'));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1/methods');

        const alert = await screen.findByRole('alert');
        expect(within(alert).getByText('Failed to load compiled methods')).not.toBeNull();
        expect(within(alert).getByText('Network request failed: connection refused')).not.toBeNull();

        fireEvent.click(within(alert).getByRole('button', {name: /Back to Overview/i}));

        expect(await screen.findByRole('heading', {name: 'session-one'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions/sess-1');
    });

    it('shows a progress indicator while a navigation loader is pending', async () => {
        let resolveSessions!: (response: Response) => void;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/api/workspaces/ws-1/sessions') && !init?.method) {
                return new Promise<Response>((resolve) => {
                    resolveSessions = resolve;
                });
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces');
        await screen.findByText('alpha');

        openWorkspace(0);

        // Ordinary navigation is indicated without replacing the current page.
        expect(await screen.findByRole('progressbar', {name: 'Loading page'})).not.toBeNull();
        expect(screen.getByText('alpha')).not.toBeNull();

        await act(async () => {
            resolveSessions(jsonResponse({workspaceName: 'alpha', sessions: [alphaSession]}));
        });

        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(screen.queryByRole('progressbar')).toBeNull();
    });

    it('hides the progress indicator when a pending navigation is cancelled', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/api/workspaces/ws-1/sessions') && !init?.method) {
                // Never settles: only leaving the route aborts this navigation.
                return new Promise<Response>(() => {
                });
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces');
        await screen.findByText('alpha');

        openWorkspace(0);
        expect(await screen.findByRole('progressbar', {name: 'Loading page'})).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'leave collection'}));

        expect(await screen.findByText('Page not found.')).not.toBeNull();
        expect(screen.queryByRole('progressbar')).toBeNull();
    });

    it('does not reuse an aborted shared session-list request', async () => {
        let firstSignal: AbortSignal | undefined;
        let secondSignal: AbortSignal | undefined;
        let resolveSecond!: (response: Response) => void;

        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/api/workspaces/ws-1/sessions') && init?.method !== 'POST') {
                firstSignal = init?.signal as AbortSignal | undefined;
                // Ignores its abort and never settles: the next navigation
                // must not join this request.
                return new Promise<Response>(() => {
                });
            }
            if (url.endsWith('/api/workspaces/ws-2/sessions') && init?.method !== 'POST') {
                secondSignal = init?.signal as AbortSignal | undefined;
                return new Promise<Response>((resolve) => {
                    resolveSecond = resolve;
                });
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces');
        await screen.findByText('alpha');

        openWorkspace(0);
        await waitFor(() => expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1));

        fireEvent.click(screen.getByRole('button', {name: 'leave collection'}));
        await waitFor(() => expect(firstSignal?.aborted).toBe(true));

        // The next navigation starts a fresh request and resolves normally.
        fireEvent.click(screen.getByRole('button', {name: 'open other session'}));
        await waitFor(() => expect(requestsFor('/api/workspaces/ws-2/sessions')).toBe(1));
        expect(secondSignal).not.toBeNull();
        expect(secondSignal).not.toBe(firstSignal);
        expect(secondSignal?.aborted).toBe(false);

        await act(async () => {
            resolveSecond(jsonResponse({workspaceName: 'beta', sessions: [betaSession]}));
        });

        expect(await screen.findByRole('heading', {name: 'session-two'})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-2/sessions/sess-2');
    });

    it('reports an unknown session instead of loading forever', async () => {
        renderRoute('/workspaces/ws-1/sessions/missing');

        expect(await screen.findByText('Session not found.')).not.toBeNull();
        expect(screen.queryByRole('heading', {name: 'session-one'})).toBeNull();

        fireEvent.click(screen.getByRole('button', {name: /Back to Sessions/i}));
        expect(await screen.findByRole('table', {name: 'Sessions'})).not.toBeNull();
    });

    it('hides retry for a malformed session id', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/sessions/not-a-uuid/parser-info')) {
                return Promise.resolve(
                    jsonResponse({code: 'INVALID_REQUEST', message: 'malformed path id'}, 400),
                );
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/not-a-uuid');

        expect(await screen.findByText(/Failed to load parser info/)).not.toBeNull();
        expect(screen.getByText(/malformed path id \(HTTP 400\)/)).not.toBeNull();
        // The URL cannot fix itself, so Retry is pointless — only the way back.
        expect(screen.queryByRole('button', {name: 'Retry'})).toBeNull();
        expect(screen.getByRole('button', {name: /Back to Sessions/i})).not.toBeNull();
    });

    it('does not render a session that belongs to another workspace', async () => {
        renderRoute('/workspaces/ws-2/sessions/sess-1');

        expect(await screen.findByText('Session not found.')).not.toBeNull();
        expect(screen.queryByRole('heading', {name: 'session-one'})).toBeNull();
    });

    it('shows the unavailable parser panel for a not-yet-parsed session', async () => {
        // The workbench always requests parser-info; a session without a
        // persisted report answers 404 REPORT_READ_FAILED, which surfaces as
        // "unavailable" rather than an error.
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/api/workspaces/ws-1/sessions') && init?.method !== 'POST') {
                return Promise.resolve(jsonResponse({
                    workspaceName: 'alpha',
                    sessions: [seedSession({
                        id: 'sess-pending',
                        name: 'session-pending',
                        state: 'PENDING',
                        status: "ERROR",
                    })],
                }));
            }
            if (url.endsWith('/parser-info')) {
                return Promise.resolve(jsonResponse({code: 'REPORT_READ_FAILED', message: 'report unreadable'}, 404));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-pending');

        expect(await screen.findByRole('heading', {name: 'sess-pending'})).not.toBeNull();
        expect(await screen.findByText(/Parser info becomes available after the compilation log is processed/),).not.toBeNull();
        expect(fetchMock.mock.calls.some(([url]) =>
            String(url).endsWith('/sessions/sess-pending/parser-info'),),).toBe(true);
    });

    it('refreshes session details each time the details page is entered', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        fireEvent.click(screen.getByRole('link', {name: 'session-one'}));
        expect(await screen.findByText('hotspot.log')).not.toBeNull();
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        expect(requestsFor('/parser-info')).toBe(1);

        fireEvent.click(
            within(screen.getByRole('navigation', {name: 'breadcrumb'})).getByRole('link', {name: 'alpha'}),
        );
        expect(await screen.findByRole('table', {name: 'Sessions'})).not.toBeNull();

        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        fireEvent.click(screen.getByRole('link', {name: 'session-one'}));
        expect(await screen.findByText('hotspot.log')).not.toBeNull();
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        expect(requestsFor('/parser-info')).toBe(2);
    });

    it('retries a failed parser-info request', async () => {
        let parserRequests = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/parser-info')) {
                parserRequests += 1;
                return Promise.resolve(
                    parserRequests === 1
                        ? jsonResponse({code: 'INTERNAL_ERROR', message: 'parser exploded'}, 500)
                        : jsonResponse(seedSessionParseInfo()),
                );
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1');

        expect(await screen.findByText(/Failed to load parser info/)).not.toBeNull();
        expect(screen.getByText(/parser exploded \(HTTP 500\)/)).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(await screen.findByText('hotspot.log')).not.toBeNull();
        expect(parserRequests).toBe(2);
    });

    it('caps long parser lists and reports the full count', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/parser-info')) {
                return Promise.resolve(jsonResponse(seedSessionParseInfo({
                    parserInfo: seedParserInfo({
                        modelClasses: Array.from({length: 150}, (_, index) => `Class${index}`),
                    }),
                })));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1');

        const heading = await screen.findByRole('heading', {name: 'Model classes (150)'});
        expect(screen.queryByText(/Show \d+ more/)).toBeNull();
        expect(heading.parentElement?.querySelectorAll('li')).toHaveLength(150);
    });

    it('summarizes application classes and JVM details from parser info', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/parser-info')) {
                return Promise.resolve(jsonResponse(seedSessionParseInfo({
                    parserInfo: seedParserInfo({
                        logFile: 'log1',
                        mainClass: 'com.observe.demo.Test',
                        vmVersion: '17.0.20.1+10-LTS',
                        baseTimestamp: 1_791_305_269_617,
                        modelClasses: [
                            'com.observe.demo.Test',
                            'java.lang.String',
                            'jdk.internal.misc.Unsafe',
                        ],
                        loggedClassLocations: [
                            String.raw`C:\observe\target\classes`,
                            String.raw`C:\observe\lib\demo.jar`,
                        ],
                        compilationLines: 48_845,
                        assemblyLines: 126_152,
                    }),
                })));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1');

        const packageChip = await screen.findByRole('button', {name: /Main-class package/});
        expect(screen.getByText('Main class')).not.toBeNull();
        expect(screen.getByText('demo.jar')).not.toBeNull();
        expect(screen.getByText('HotSpot LogCompilation')).not.toBeNull();
        expect(screen.getByText('17.0.20.1+10-LTS')).not.toBeNull();
        expect(screen.getByText('JITWatch 1.7.0')).not.toBeNull();
        expect(screen.getAllByText('com.observe.demo.Test').length).toBeGreaterThan(0);
        expect(screen.getByText('Base timestamp')).not.toBeNull();
        expect(screen.getByText('2026-10-06 12:47')).not.toBeNull();
        expect(screen.queryByText(/ms\)/)).toBeNull();
        expect(screen.getByText('Complete')).not.toBeNull();

        fireEvent.click(packageChip);

        expect(screen.queryByText('java.lang.String')).toBeNull();
        expect(screen.getAllByText('com.observe.demo.Test').length).toBeGreaterThan(0);
    });

    it('does not keep a breadcrumb name from another workspace', async () => {
        renderRoute('/workspaces/ws-1/sessions/sess-1');

        expect(await screen.findByText('hotspot.log')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'open other workspace session'}));

        expect(await screen.findByText('Session not found.')).not.toBeNull();
        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        expect(within(navigation).queryByText('session-one')).toBeNull();
        expect(await within(navigation).findByText('beta')).not.toBeNull();
    });

    it('does not navigate when a session action button is used', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');
        // Delete button click opens the delete dialog without navigating away.
        // (There is no Upload action per the one-upload-per-session rule.)
        const deleteButton = screen.getByRole('button', {
            name: 'Delete session session-one',
        });
        await waitFor(() => expect(deleteButton).toHaveProperty('disabled', false));

        fireEvent.click(deleteButton);

        expect(await screen.findByRole('dialog', {name: /Delete Session/})).not.toBeNull();
        expect(currentPath()).toBe('/workspaces/ws-1/sessions');
    });

    it('keeps the workspace session count in sync after creating a session', async () => {
        let sessionCreated = false;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.endsWith('/api/workspaces/ws-1/sessions') && init?.method === 'POST') {
                sessionCreated = true;
                return Promise.resolve(jsonResponse(seedCreatedSession(), 201));
            }
            if (url.endsWith('/api/workspaces/ws-1/sessions') && !init?.method) {
                // The revalidated list includes the created session.
                return Promise.resolve(jsonResponse({
                    workspaceName: 'alpha', sessions: sessionCreated
                        ? [seedCreatedSession(), alphaSession]
                        : [alphaSession]
                }));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        await screen.findByRole('dialog', {name: 'Create New Session'});
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'fresh-run'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'fresh-run.log')]}},
        );
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        // The mutation revalidates: the created session arrives with the list.
        expect(
            await within(await screen.findByRole('table', {name: 'Sessions'})).findByText('fresh-run'),
        ).not.toBeNull();

        clickBreadcrumb();

        // The workspace count rides on the revalidated collection (seed has 2).
        const alphaRow = await screen.findByRole('row', {name: /alpha/});
        expect(within(alphaRow).getByText('2')).not.toBeNull();
    });

    it('keeps a single shared shell across routes', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        const banner = screen.getByRole('banner');
        const main = screen.getByRole('main');
        expect(screen.getAllByText('JIT Observatory')).toHaveLength(1);

        clickBreadcrumb();
        await waitFor(() => expect(currentPath()).toBe('/workspaces'));

        expect(screen.getByRole('banner')).toBe(banner);
        expect(screen.getByRole('main')).toBe(main);
        expect(screen.getAllByText('JIT Observatory')).toHaveLength(1);
    });

    it('keeps the shell and workspace breadcrumb visible when the session loader fails', async () => {
        renderRoute('/workspaces/ws-1/sessions/missing');

        expect(await screen.findByText('Session not found.')).not.toBeNull();

        // The failure only replaces the workbench content: the shell frame
        // and the workspace-level breadcrumb stay mounted.
        expect(within(screen.getByRole('banner')).getByText('JIT Observatory')).not.toBeNull();
        const navigation = screen.getByRole('navigation', {name: 'breadcrumb'});
        expect(within(navigation).getByText('alpha').getAttribute('aria-current')).toBe('page');
        expect(within(navigation).queryByText('session-one')).toBeNull();

        expect(screen.getByRole('button', {name: /Back to Sessions/i})).not.toBeNull();
        expect(screen.queryByRole('button', {name: 'Retry'})).toBeNull();
    });

    it('treats a malformed parser-info body as a retryable route error', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            if (String(input).endsWith('/parser-info')) {
                return Promise.resolve(jsonResponse({unexpected: 'shape'}, 200));
            }
            return defaultFetch(input, init);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1');

        expect(await screen.findByText(/Malformed response body/)).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Retry'})).not.toBeNull();
    });

    it('cancels a pending session loader request when navigating away', async () => {
        renderRoute('/workspaces/ws-1/sessions');
        await screen.findByText('session-one');

        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            if (String(input).endsWith('/parser-info')) {
                return new Promise<Response>(() => {
                });
            }
            return defaultFetch(input);
        });

        fireEvent.click(screen.getByRole('link', {name: 'session-one'}));

        await waitFor(() => {
            const call = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/parser-info'));
            expect(call).toBeDefined();
        });
        const signal = (
            fetchMock.mock.calls.find(([url]) => String(url).endsWith('/parser-info'))![1] as RequestInit
        ).signal as AbortSignal;
        expect(signal.aborted).toBe(false);

        // Leaving the route before the loader settles aborts its request.
        fireEvent.click(screen.getByRole('button', {name: 'history back'}));

        expect(await screen.findByRole('table', {name: 'Sessions'})).not.toBeNull();
        expect(signal.aborted).toBe(true);
    });

    it('shows the workspace entry fallback while a deep-linked session is loading', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            if (String(input).endsWith('/parser-info')) {
                return new Promise<Response>(() => {
                });
            }
            return defaultFetch(input);
        });

        renderRoute('/workspaces/ws-1/sessions/sess-1');

        // The shell stays up while the initial loaders run: the workspace
        // context route is the shallowest pending loader, so its fallback
        // announces the load (initial loaders settle atomically — no deeper
        // fallback can take over mid-load).
        expect(screen.getByRole('banner')).not.toBeNull();
        expect(await screen.findByText('Loading sessions...')).not.toBeNull();
        expect(screen.getByRole('navigation', {name: 'breadcrumb'})).not.toBeNull();
    });
});

describe('browser history', () => {
    it('handles window back and forward navigation', async () => {
        window.history.replaceState(null, '', '/workspaces');
        const router = createBrowserRouter(routesWithProbe());
        render(<RouterProvider router={router}/>);

        await screen.findByText('alpha');
        openWorkspace(0);
        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(window.location.pathname).toBe('/workspaces/ws-1/sessions');

        act(() => window.history.back());
        await waitFor(() => expect(window.location.pathname).toBe('/workspaces'));
        expect(await screen.findByText('alpha')).not.toBeNull();

        act(() => window.history.forward());
        expect(await screen.findByText('session-one')).not.toBeNull();
        await waitFor(() => expect(window.location.pathname).toBe('/workspaces/ws-1/sessions'));
        // History navigation reloads every page entry: /workspaces (1) and
        // back to /workspaces (2) fetch the collection; each sessions entry
        // fetches its list once (layout + index share one request).
        await waitFor(() => {
            expect(requestsFor('/api/workspaces')).toBe(2);
            expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(2);
        });
    });
});
