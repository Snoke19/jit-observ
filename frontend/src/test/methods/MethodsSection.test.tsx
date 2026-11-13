import {cleanup, render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter, Outlet, Route, Routes} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {CompiledMethod, CompiledMethodsReport} from '@/lib/api';
import {MethodsSection} from '@/features/methods/MethodsSection.tsx';
import type {AnalysisOutletContext} from '@/features/workbench/overview/analysis-outlet-context.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

let nextCompileId = 1;

function seedEntry(overrides: Partial<CompiledMethod['compilations'][number]> = {}): CompiledMethod['compilations'][number] {
    const compileId = String(nextCompileId++);
    return {
        compileId,
        compiler: 'c2',
        compileKind: 'normal',
        level: 4,
        osrBci: null,
        nativeSize: 1024,
        codeSize: 2048,
        bytecodeSize: 100,
        queuedSeconds: 1,
        startSeconds: 1.5,
        emitSeconds: 2,
        durationSeconds: 0.5,
        emitted: true,
        finished: true,
        success: true,
        hotCount: null,
        count: null,
        backedgeCount: null,
        iicount: null,
        compilerThread: 'C2 CompilerThread1',
        inline: {
            inlined: 2,
            failed: 1,
            calls: 3,
            maxParseDepth: 2,
            firstFailureReason: 'virtual call',
            decisions: 3,
            display: '2/3',
            empty: false
        },
        lifecycle: {
            invalidationCount: 0,
            invalidatedSeconds: null,
            deoptReasons: [],
            trapReasons: [],
            lastTrapSeconds: null,
            untimedDeoptCount: 0,
            invalidatedAtLine: null,
            empty: true
        },
        failed: false,
        osr: false,
        c2n: false,
        unfinished: false,
        ...overrides,
    };
}

function seedMethod(overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    const compilations = overrides.compilations ?? [seedEntry()];
    const emittedCount = compilations.filter((entry) => entry.emitted).length;
    return {
        memberSignature: 'com.demo.Test.run',
        classSignature: 'com.demo.Test',
        memberName: 'run',
        returnTypeName: 'int',
        paramTypeNames: ['long'],
        constructor: false,
        compiled: emittedCount > 0,
        hasClassBytecode: true,
        missingClassDefinition: false,
        compilations,
        compilationCount: compilations.length,
        emittedCount,
        unknownNativeSizeCount: 0,
        nativeBytesKnown: 1024,
        firstEmitSeconds: 2,
        lastEmitSeconds: 2,
        emitted: emittedCount > 0,
        ...overrides,
    };
}

function seedReport(methods: CompiledMethod[], overrides: Partial<CompiledMethodsReport> = {}): CompiledMethodsReport {
    return {
        modelClassCount: 9,
        rootPackageCount: 2,
        memberCount: 40,
        compiledMemberCount: methods.length,
        compilationCount: methods.reduce((sum, method) => sum + method.compilationCount, 0),
        emittedCount: methods.reduce((sum, method) => sum + method.emittedCount, 0),
        unfinishedCount: 0,
        failedCount: 0,
        c1Count: 0,
        c2Count: 1,
        c2nCount: 0,
        osrCount: 0,
        nativeBytesKnown: 1024,
        unknownNativeSizeCount: 0,
        nmethodTagsInLog: 1,
        droppedCompilations: 0,
        codeCacheCompilationEvents: 1,
        lifecycleSummary: '',
        methods,
        warnings: [],
        summary: '',
        ...overrides,
    };
}

const populatedReport = seedReport([
    seedMethod({memberSignature: 'com.demo.Alpha.compute', memberName: 'compute', classSignature: 'com.demo.Alpha'}),
    seedMethod({
        memberSignature: 'com.demo.Beta.step',
        memberName: 'step',
        classSignature: 'com.demo.Beta',
        compilations: [seedEntry({compiler: 'c1', level: 3}), seedEntry({emitSeconds: 4})],
    }),
]);

function renderSection() {
    const context: AnalysisOutletContext = {
        workspaceId: 'ws-1',
        sessionId: 'sess-1',
        session: {id: 'sess-1', name: 'demo run', state: 'DONE', status: 'OK'},
        parser: {status: 'unavailable'},
    };

    render(
        <MemoryRouter initialEntries={['/workspaces/ws-1/sessions/sess-1/methods']}>
            <Routes>
                <Route path="/workspaces/:workspaceId/sessions/:sessionId" element={<Outlet context={context}/>}>
                    <Route path="methods" element={<MethodsSection/>}/>
                </Route>
            </Routes>
        </MemoryRouter>,
    );
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
    nextCompileId = 1;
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

        // Primary statistics come from the backend counters.
        expect(screen.getByText('Compiled methods')).not.toBeNull();
        expect(screen.getByText('Compilation attempts')).not.toBeNull();

        // The latest emission of step (c1, level 3) drives the row values:
        // sorted by attempts desc both have one attempt, tie broken by name.
        const rows = screen.getAllByRole('row');
        expect(rows.length).toBe(3); // header + 2 methods
    });

    it('shows report warnings', async () => {
        fetchMock.mockResolvedValue(jsonResponse(seedReport([seedMethod()], {
            warnings: ['155 compilations have no @nmsize: either a truncated log or a c2n stub.'],
        })));
        renderSection();

        expect(await screen.findByRole('note', {name: 'Report warnings'})).not.toBeNull();
        expect(screen.getByText(/no @nmsize/)).not.toBeNull();
    });

    it('filters by search query', async () => {
        const user = userEvent.setup();
        fetchMock.mockResolvedValue(jsonResponse(populatedReport));
        renderSection();

        await screen.findByText('compute');
        await user.type(screen.getByLabelText('Search methods'), 'alpha');

        await waitFor(() => {
            expect(screen.queryByText('step')).toBeNull();
        });
        expect(screen.getByText('compute')).not.toBeNull();
    });

    it('shows the no-results state when nothing matches', async () => {
        const user = userEvent.setup();
        fetchMock.mockResolvedValue(jsonResponse(populatedReport));
        renderSection();

        await screen.findByText('compute');
        await user.type(screen.getByLabelText('Search methods'), 'no-such-method');

        expect(await screen.findByText('No methods match the current search and filters.')).not.toBeNull();
    });

    it('opens the detail panel with the compilation history on row click', async () => {
        const user = userEvent.setup();
        fetchMock.mockResolvedValue(jsonResponse(populatedReport));
        renderSection();

        await user.click(await screen.findByText('compute'));

        const panel = await screen.findByRole('complementary', {name: /Compilation history of compute/});
        expect(panel).not.toBeNull();
        expect(screen.getAllByText(/#\d/).length).toBeGreaterThan(0);
        expect(screen.getByText('Inlining')).not.toBeNull();
        expect(screen.getByText('First failure:')).not.toBeNull();
    });

    it('renders the empty state when the report lists no methods', async () => {
        fetchMock.mockResolvedValue(jsonResponse(seedReport([], {
            compiledMemberCount: 0,
            compilationCount: 0,
            emittedCount: 0,
            c2Count: 0,
            nativeBytesKnown: 0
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

    it('renders network failures with the error copy convention', async () => {
        fetchMock.mockRejectedValue(new TypeError('Network request failed'));
        renderSection();

        expect(await screen.findByText(/Failed to load compiled methods/)).not.toBeNull();
    });
});
