import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {act, cleanup, render, screen, waitFor} from '@testing-library/react';
import {appRoutes} from '@/app/router.tsx';
import type {CompiledMethodsReport, ParserInfo, Session, SessionParseInfo, SessionSummary,} from '@/lib/api/types.ts';
import {METHODS_ROUTE_ID, type MethodsLoaderData} from '@/features/workbench/methods/methodsLoader.ts';
import {SESSION_ROUTE_ID, type SessionLoaderData} from '@/features/workbench/overview/sessionLoader.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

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

function seedMethodsReport(): CompiledMethodsReport {
    const method = {
        methodId: 'method-1',
        compileId: '1',
        methodName: 'run',
        signature: 'example.Foo',
        returnTypeName: 'void',
        paramTypeNames: ['int'],
        lastCompiler: 'C2' as const,
        lastCompilationKind: null,
        lastLevel: 'LEVEL_4' as const,
        iicount: null,
        nativeSize: 1024,
        totalCompiles: 1,
        compilerCounts: [{compiler: 'C2' as const, compilationKind: null}],
        queuedMillis: 1000,
        compileStartMillis: 1500,
        methodEmitMillis: 2000,
    };
    return {methods: [method]};
}

function seedPagedMethodsReport(overrides: { limit?: number; offset?: number; total?: number } = {}) {
    const report = seedMethodsReport();
    const limit = overrides.limit ?? 10;
    const offset = overrides.offset ?? 0;
    const total = overrides.total ?? 25;
    const totalPages = total > 0 ? Math.ceil(total / limit) : 0;
    return {
        data: report,
        pagination: {
            limit,
            offset,
            total,
            totalPages,
            hasNext: offset + limit < total,
            hasPrevious: offset > 0,
        },
    };
}

const betaSession = seedSession({id: 'sess-2', name: 'session-two'});

function defaultFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
    const url = new URL(String(input), 'http://localhost').pathname;
    if (url.endsWith('/api/workspaces/ws-1/sessions') && init?.method === 'POST') {
        return Promise.resolve(jsonResponse(seedCreatedSession(), 201));
    }
    if (url.endsWith('/api/workspaces/ws-1/sessions')) {
        return Promise.resolve(jsonResponse({workspaceName: 'alpha', sessions: [alphaSession, betaSession]}));
    }
    for (const sessionId of ['sess-1', 'sess-2']) {
        const base = `/workspaces/ws-1/sessions/${sessionId}`;
        if (url.endsWith(`${base}/methods`)) {
            return Promise.resolve(jsonResponse(seedPagedMethodsReport()));
        }
        if (url.endsWith(`${base}/methods-packages`)) {
            return Promise.resolve(jsonResponse({}));
        }
        if (url.endsWith(`${base}/methods/statistics`)) {
            return Promise.resolve(jsonResponse({
                compiledMemberCount: 1,
                compilationCount: 1,
                emittedCount: 1,
                failedCount: 0,
                staleCount: 0,
                compilersCount: {C2: 1},
                compilationKindsCount: {},
                levelsCount: {LEVEL_4: 1},
                nativeBytesKnown: 1024,
            }));
        }
        if (url.endsWith(`${base}/parser-info`)) {
            return Promise.resolve(jsonResponse(seedSessionParseInfo({
                sessionId,
                sessionName: sessionId === 'sess-1' ? 'session-one' : 'session-two',
            })));
        }
    }
    return Promise.resolve(
        jsonResponse({code: 'WORKSPACE_NOT_FOUND', message: 'workspace not found'}, 404),
    );
}

function pageForOffset(offset: number) {
    const page = seedPagedMethodsReport({limit: 10, offset, total: 25});
    const first = page.data.methods[0];
    if (first) first.methodName = `page-${offset}`;
    return page;
}

function requestsFor(path: string): number {
    return fetchMock.mock.calls.filter(([url]) => {
        const urlStr = String(url);
        const pathname = urlStr.split('?')[0];
        return pathname.endsWith(path);
    }).length;
}

function renderApp(initialEntry: string) {
    const router = createMemoryRouter(appRoutes(), {initialEntries: [initialEntry]});
    render(<RouterProvider router={router}/>);
    return router;
}

describe('pagination revalidation', () => {
    beforeEach(() => {
        fetchMock.mockReset();
        fetchMock.mockImplementation(defaultFetch);
        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        cleanup();
        vi.unstubAllGlobals();
    });

    it('loads parent data and methods datasets on initial methods page entry', async () => {
        renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');

        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(1);
            expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(1);
        });

        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        expect(fetchMock.mock.calls.some(([url]) =>
            String(url).endsWith('/sessions/sess-1/parser-info'))).toBe(true);
        // Package options load lazily on the first search-field interaction.
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(0);
    });

    it('does not re-fetch sessions or parser-info during pagination-only navigation', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');

        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessions = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfo = requestsFor('/parser-info');
        const initialMethods = requestsFor('/sessions/sess-1/methods');
        const initialStatistics = requestsFor('/sessions/sess-1/methods/statistics');
        const initialPackages = requestsFor('/sessions/sess-1/methods-packages');

        expect(initialSessions).toBe(1);
        expect(initialParserInfo).toBe(1);
        expect(initialMethods).toBe(1);
        expect(initialStatistics).toBe(1);
        expect(initialPackages).toBe(0);

        await act(async () => {
            router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=10');
        });

        await waitFor(() => expect(router.state.location.search).toContain('offset=10'));
        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(initialMethods + 1);
        });

        // Pagination changes only the table page; session-level metadata is unchanged.
        expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(initialStatistics);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(initialPackages);
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessions);
        expect(requestsFor('/parser-info')).toBe(initialParserInfo);
    });

    it('does not re-fetch sessions, parser-info or session metadata on search change', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');

        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessions = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfo = requestsFor('/parser-info');
        const initialMethods = requestsFor('/sessions/sess-1/methods');
        const initialStatistics = requestsFor('/sessions/sess-1/methods/statistics');
        const initialPackages = requestsFor('/sessions/sess-1/methods-packages');

        await act(async () => {
            router.navigate(
                '/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0&search=run',
            );
        });
        await waitFor(() => expect(router.state.location.search).toContain('search=run'));
        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(initialMethods + 1);
        });

        // Only the paged methods report reloads; session-level metadata is unchanged.
        expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(initialStatistics);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(initialPackages);
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessions);
        expect(requestsFor('/parser-info')).toBe(initialParserInfo);
    });

    it('re-fetches parent loaders when navigating away from Methods to the session overview', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');

        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessions = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfo = requestsFor('/parser-info');

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1'); // overview, search dropped
        });

        await waitFor(() =>
            expect(router.state.location.pathname).toBe('/workspaces/ws-1/sessions/sess-1'),
        );

        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessions + 1);
        expect(requestsFor('/parser-info')).toBe(initialParserInfo + 1);
    });

    it('does not re-fetch parent loaders on a package-filter-only change', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessions = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfo = requestsFor('/parser-info');
        const initialMethods = requestsFor('/sessions/sess-1/methods');
        const initialStatistics = requestsFor('/sessions/sess-1/methods/statistics');
        const initialPackages = requestsFor('/sessions/sess-1/methods-packages');

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0&packageFilter=com.demo');
        });
        await waitFor(() => expect(router.state.location.search).toContain('packageFilter=com.demo'));
        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(initialMethods + 1);
        });

        // Only the paged methods report reloads; session-level metadata is unchanged.
        expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(initialStatistics);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(initialPackages);
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessions);
        expect(requestsFor('/parser-info')).toBe(initialParserInfo);
    });

    it('does not re-fetch parent loaders when search, package filter and pagination change together', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessions = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfo = requestsFor('/parser-info');
        const initialMethods = requestsFor('/sessions/sess-1/methods');
        const initialStatistics = requestsFor('/sessions/sess-1/methods/statistics');
        const initialPackages = requestsFor('/sessions/sess-1/methods-packages');

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=20&offset=20&search=run&packageFilter=com.demo');
        });
        await waitFor(() => expect(router.state.location.search).toContain('offset=20'));
        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(initialMethods + 1);
        });

        // Only the paged methods report reloads; session-level metadata is unchanged.
        expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(initialStatistics);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(initialPackages);
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessions);
        expect(requestsFor('/parser-info')).toBe(initialParserInfo);
    });

    it('navigating to a genuinely different session fetches all datasets for the new session', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const sess1Methods = requestsFor('/sessions/sess-1/methods');

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-2/methods?limit=10&offset=0');
        });
        await waitFor(() => {
            expect(requestsFor('/sessions/sess-2/methods')).toBe(1);
            expect(requestsFor('/sessions/sess-2/methods/statistics')).toBe(1);
        });

        expect(requestsFor('/sessions/sess-2/parser-info')).toBe(1);
        expect(requestsFor('/sessions/sess-2/methods/statistics')).toBe(1);
        expect(requestsFor('/sessions/sess-2/methods-packages')).toBe(0);
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        expect(requestsFor('/sessions/sess-1/methods')).toBe(sess1Methods);

        const sessionData = router.state.loaderData[SESSION_ROUTE_ID] as SessionLoaderData;
        expect(sessionData.session?.name).toBe('session-two');
    });

    it('explicit same-URL navigation re-runs all three loaders', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        // Hold the methods request open so the navigation's loading state stays
        // observable. Instant mock responses collapse idle -> loading -> idle
        // before React renders, hiding the same-URL refresh signal from the
        // metadata hook.
        let resolveMethods!: (response: Response) => void;
        fetchMock.mockImplementation((input, init) => {
            if (String(input).split('?')[0].endsWith('/sessions/sess-1/methods')) {
                return new Promise<Response>((resolve) => {
                    resolveMethods = resolve;
                });
            }
            return defaultFetch(input, init);
        });

        act(() => {
            void router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        });

        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(2);
            // The same-URL refresh signal re-runs the session metadata requests.
            expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(2);
        });

        await act(async () => {
            resolveMethods(jsonResponse(seedPagedMethodsReport()));
        });

        await waitFor(() => expect(router.state.navigation.state).toBe('idle'));
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(2);
        expect(requestsFor('/parser-info')).toBe(2);
        // Packages were never requested: they load lazily on search-field interaction.
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(0);
    });

    it('router.revalidate() re-runs all three loaders', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        await act(async () => {
            router.revalidate();
        });

        await waitFor(() => {
            expect(requestsFor('/sessions/sess-1/methods')).toBe(2);
            expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(2);
        });
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(2);
        expect(requestsFor('/parser-info')).toBe(2);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(0);
    });

    it('hash-only navigation re-runs no loaders', async () => {
        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0#row-5');
        });

        expect(router.state.location.hash).toBe('#row-5');
        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1);
        expect(requestsFor('/parser-info')).toBe(1);
        expect(requestsFor('/sessions/sess-1/methods')).toBe(1);
        expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(1);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(0);
    });

    it('query change on an unrelated route (sessions list) preserves default revalidation', async () => {
        const router = renderApp('/workspaces/ws-1/sessions?limit=10&offset=0');
        await waitFor(() => expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(1));

        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions?limit=10&offset=10');
        });
        await waitFor(() => expect(router.state.location.search).toContain('offset=10'));

        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(2);
        expect(requestsFor('/parser-info')).toBe(0);
    });

    it('rapid pagination: superseded requests are aborted, latest wins, parents stay cached', async () => {
        type MethodsCall = {
            signal: AbortSignal | null;
            resolve: (data: unknown) => void;
        };
        const methodsCalls: MethodsCall[] = [];

        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const pathname = new URL(String(input), 'http://localhost').pathname;
            if (pathname.endsWith('/workspaces/ws-1/sessions/sess-1/methods')) {
                return new Promise<Response>((resolve, reject) => {
                    const signal = init?.signal ?? null;
                    if (signal?.aborted) {
                        reject(new DOMException('The operation was aborted.', 'AbortError'));
                        return;
                    }
                    // Mirror real fetch: an aborted request rejects with AbortError.
                    signal?.addEventListener('abort', () => {
                        reject(new DOMException('The operation was aborted.', 'AbortError'));
                    }, {once: true});
                    methodsCalls.push({signal, resolve: (data) => resolve(jsonResponse(data))});
                });
            }
            return defaultFetch(input, init);
        });

        const router = renderApp('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=0');

        await waitFor(() => expect(methodsCalls.length).toBe(1));
        await act(async () => {
            methodsCalls[0].resolve(pageForOffset(0));
        });
        await screen.findByPlaceholderText('Search or filter by package...');
        await screen.findByText('Compilation attempts');

        const initialSessions = requestsFor('/api/workspaces/ws-1/sessions');
        const initialParserInfo = requestsFor('/parser-info');
        expect(initialSessions).toBe(1);
        expect(initialParserInfo).toBe(1);
        const initialStatistics = requestsFor('/sessions/sess-1/methods/statistics');
        const initialPackages = requestsFor('/sessions/sess-1/methods-packages');
        expect(initialStatistics).toBe(1);
        expect(initialPackages).toBe(0);

        // Two rapid navigations while the previous Methods request is still pending.
        act(() => {
            void router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=10');
        });
        await waitFor(() => expect(methodsCalls.length).toBe(2));
        act(() => {
            void router.navigate('/workspaces/ws-1/sessions/sess-1/methods?limit=10&offset=20');
        });
        await waitFor(() => expect(methodsCalls.length).toBe(3));

        // React Router aborts the superseded navigation's loader signal (verified:
        // AbortError reason) and keeps the latest active. apiFetch forwards
        // request.signal to fetch, so the captured signal is the loader's signal.
        expect(methodsCalls[1].signal?.aborted).toBe(true);
        expect(methodsCalls[2].signal?.aborted).toBe(false);

        // Resolve the latest; the superseded one already rejected via abort, so
        // resolving it afterwards is a safe no-op and cannot overwrite the page.
        await act(async () => {
            methodsCalls[2].resolve(pageForOffset(20));
        });
        await waitFor(() => {
            expect(router.state.location.search).toContain('offset=20');
            const data = router.state.loaderData[METHODS_ROUTE_ID] as MethodsLoaderData;
            expect(data.pagination.offset).toBe(20);
        });
        await act(async () => {
            methodsCalls[1].resolve(pageForOffset(10));
        });

        // Final URL and the data the page renders correspond to the latest offset.
        const finalData = router.state.loaderData[METHODS_ROUTE_ID] as MethodsLoaderData;
        expect(router.state.location.search).toContain('offset=20');
        expect(finalData.pagination.offset).toBe(20);
        expect(finalData.report.methods[0]?.methodName).toBe('page-20');

        expect(requestsFor('/api/workspaces/ws-1/sessions')).toBe(initialSessions);
        expect(requestsFor('/parser-info')).toBe(initialParserInfo);
        expect(methodsCalls.length).toBe(3);
        expect(requestsFor('/sessions/sess-1/methods/statistics')).toBe(initialStatistics);
        expect(requestsFor('/sessions/sess-1/methods-packages')).toBe(initialPackages);
    });
});
