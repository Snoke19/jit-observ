import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {ParserInfo, Session, WorkspaceSummary} from '@/lib/api/types.ts';
import {
    API_BASE_URL,
    ApiError,
    apiFetch,
    isCompiledMethodsReport,
    isSession,
    isSessionParseInfo,
    isWorkspaceSummaryArray,
} from '@/lib/api/client.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function textResponse(body: string, status: number, contentType = 'text/plain'): Response {
    return new Response(body, {
        status,
        headers: {'Content-Type': contentType},
    });
}

function lastFetchCall(): [string, RequestInit] {
    const call = fetchMock.mock.calls.at(-1);
    if (!call) {
        throw new Error('fetch was not called');
    }
    return [String(call[0]), call[1] as RequestInit];
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('apiFetch', () => {
    it('resolves the parsed JSON body from a successful response', async () => {
        const workspace: WorkspaceSummary = {
            id: 'ws-1',
            name: 'alpha',
            description: null,
            createdAt: '2026-10-06T10:00:00Z',
            sessionCount: 0,
        };
        fetchMock.mockResolvedValueOnce(jsonResponse(workspace));

        const result = await apiFetch<WorkspaceSummary>('/api/workspaces/ws-1');

        expect(result).toEqual(workspace);
        const [url, init] = lastFetchCall();
        expect(url).toBe(`${API_BASE_URL}/api/workspaces/ws-1`);
        expect(init.method).toBeUndefined();
        expect(init.body).toBeUndefined();
        expect((init.headers as Headers).has('Content-Type')).toBe(false);
    });

    it('serializes a plain-object body as JSON and keeps the request options', async () => {
        fetchMock.mockResolvedValueOnce(jsonResponse({id: 'ws-1'}, 201));

        await apiFetch('/api/workspaces', {
            method: 'POST',
            body: {name: 'alpha'},
        });

        const [, init] = lastFetchCall();
        expect(init.method).toBe('POST');
        expect(init.body).toBe(JSON.stringify({name: 'alpha'}));
        expect((init.headers as Headers).get('Content-Type')).toBe(
            'application/json',
        );
    });

    it('does not treat URLSearchParams / ArrayBuffer as plain JSON bodies', async () => {
        fetchMock.mockResolvedValueOnce(jsonResponse({ok: true}));

        const params = new URLSearchParams({q: 'x'});
        await apiFetch('/search', {method: 'POST', body: params});

        const [, init] = lastFetchCall();
        expect(init.body).toBe(params);
        expect((init.headers as Headers).has('Content-Type')).toBe(false);
    });

    it('resolves undefined for a 204 No Content response', async () => {
        fetchMock.mockResolvedValueOnce(new Response(null, {status: 204}));

        await expect(
            apiFetch<void>('/api/workspaces/ws-1', {method: 'DELETE'}),
        ).resolves.toBeUndefined();

        expect(lastFetchCall()[1].method).toBe('DELETE');
    });

    it('normalizes a non-JSON 2xx body to an ApiError instead of leaking SyntaxError', async () => {
        fetchMock.mockResolvedValueOnce(
            new Response('<html lang="eng">ok</html>', {
                status: 200,
                headers: {'Content-Type': 'text/html'},
            }),
        );

        const request = apiFetch('/api/workspaces/ws-1');

        await expect(request).rejects.toBeInstanceOf(ApiError);
        await expect(request).rejects.toMatchObject({
            name: 'ApiError',
            status: 200,
            code: 'INTERNAL_ERROR',
            message: 'Malformed response body',
        });
    });

    it('rejects with ApiError preserving the HTTP status, recognized code, and message', async () => {
        fetchMock.mockResolvedValueOnce(
            jsonResponse(
                {code: 'WORKSPACE_NOT_FOUND', message: 'workspace missing'},
                404,
            ),
        );

        const request = apiFetch('/api/workspaces/missing');

        await expect(request).rejects.toBeInstanceOf(ApiError);
        await expect(request).rejects.toMatchObject({
            name: 'ApiError',
            status: 404,
            code: 'WORKSPACE_NOT_FOUND',
            message: 'workspace missing',
        });
    });

    it('accepts every spec-defined error code', async () => {
        const codes: Array<{ code: string; status: number }> = [
            {code: 'WORKSPACE_NOT_FOUND', status: 404},
            {code: 'SESSION_NOT_FOUND', status: 404},
            {code: 'SESSION_NOT_PENDING', status: 409},
            {code: 'INVALID_REQUEST', status: 400},
            {code: 'PAYLOAD_TOO_LARGE', status: 413},
            {code: 'INVALID_LOG', status: 422},
            {code: 'REPORT_READ_FAILED', status: 422},
            {code: 'STORAGE_ERROR', status: 500},
            {code: 'WORKSPACE_NAME_CONFLICT', status: 409},
            {code: 'INTERNAL_ERROR', status: 500},
        ];
        for (const {code, status} of codes) {
            fetchMock.mockResolvedValueOnce(
                jsonResponse({code, message: `msg for ${code}`}, status),
            );
            await expect(apiFetch('/x')).rejects.toMatchObject({code, status});
        }
    });

    it('falls back to INTERNAL_ERROR when the error code is an unknown string', async () => {
        fetchMock.mockResolvedValueOnce(
            jsonResponse({code: 'NOT_A_REAL_CODE', message: 'surprise!'}, 500),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 500,
            code: 'INTERNAL_ERROR',
            // Preserve the server message when present.
            message: 'surprise!',
        });
    });

    it('falls back to INTERNAL_ERROR for a malformed error response (wrong shape)', async () => {
        fetchMock.mockResolvedValueOnce(
            jsonResponse({error: 'oops', detail: 'something broke'}, 500),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 500,
            code: 'INTERNAL_ERROR',
            message: 'Request failed with status 500',
        });
    });

    it('falls back to INTERNAL_ERROR when an HTTP error body is not valid JSON', async () => {
        fetchMock.mockResolvedValueOnce(
            textResponse('Bad Gateway', 502, 'text/html'),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 502,
            code: 'INTERNAL_ERROR',
            message: 'Request failed with status 502',
        });
    });

    it('falls back to INTERNAL_ERROR for invalid JSON in a successful response', async () => {
        // Response.json() will throw SyntaxError on truly invalid JSON text.
        fetchMock.mockResolvedValueOnce(
            textResponse('{not valid json', 200, 'application/json'),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 200,
            code: 'INTERNAL_ERROR',
            message: 'Malformed response body',
        });
    });

    it('falls back to INTERNAL_ERROR for a JSON body that is not a spec error (non-object)', async () => {
        fetchMock.mockResolvedValueOnce(
            jsonResponse('just a string', 500),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 500,
            code: 'INTERNAL_ERROR',
            message: 'Request failed with status 500',
        });
    });

    it('falls back to INTERNAL_ERROR for a non-JSON error body', async () => {
        fetchMock.mockResolvedValueOnce(
            new Response('<html lang="eng">Bad Gateway</html>', {
                status: 502,
                headers: {'Content-Type': 'text/html'},
            }),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 502,
            code: 'INTERNAL_ERROR',
            message: 'Request failed with status 502',
        });
    });

    it('falls back to INTERNAL_ERROR for a JSON body that is not a spec error', async () => {
        fetchMock.mockResolvedValueOnce(
            jsonResponse({error: 'unexpected shape'}, 500),
        );

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 500,
            code: 'INTERNAL_ERROR',
            message: 'Request failed with status 500',
        });
    });

    it('normalizes a transport failure to INTERNAL_ERROR with status 0', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 0,
            code: 'INTERNAL_ERROR',
            message: 'connection refused',
        });
    });

    it('uses a fallback message for a non-Error transport rejection', async () => {
        fetchMock.mockRejectedValueOnce('offline');

        await expect(apiFetch('/api/workspaces')).rejects.toMatchObject({
            name: 'ApiError',
            status: 0,
            code: 'INTERNAL_ERROR',
            message: 'Network request failed',
        });
    });

    it('sends FormData as-is without setting Content-Type or a boundary', async () => {
        const file = new File(['log line'], 'session.log', {
            type: 'text/plain',
        });
        const form = new FormData();
        form.append('name', 'fresh-run');
        form.append('log', file);
        const created: Session = {
            id: 'sess-1',
            name: 'fresh-run',
            workspaceId: 'ws-1',
            state: 'DONE',
            status: 'OK',
            createdAt: '2026-10-06T10:00:00Z',
            reportSize: 8,
            done: true,
        };
        fetchMock.mockResolvedValueOnce(jsonResponse(created, 201));

        await apiFetch('/api/workspaces/ws-1/sessions', {
            method: 'POST',
            body: form,
            validate: isSession,
        });

        const [url, init] = lastFetchCall();
        expect(url).toBe(`${API_BASE_URL}/api/workspaces/ws-1/sessions`);
        expect(init.method).toBe('POST');
        expect(init.body).toBe(form);
        const headers = init.headers as Headers;
        expect(headers.has('Content-Type')).toBe(false);
        expect(headers.get('Content-Type')).toBeNull();
        const sent = init.body as FormData;
        expect(sent.get('name')).toBe('fresh-run');
        expect((sent.get('log') as File).name).toBe('session.log');
        expect((sent.get('log') as File).size).toBe('log line'.length);
    });

    it('forwards the abort signal and surfaces a cancellation as a normalized transport failure', async () => {
        const controller = new AbortController();
        let receivedSignal: AbortSignal | undefined;
        fetchMock.mockImplementation(
            (_input: RequestInfo | URL, init?: RequestInit) => {
                receivedSignal = init?.signal ?? undefined;
                return new Promise<Response>((_resolve, reject) => {
                    init?.signal?.addEventListener('abort', () => {
                        reject(
                            new DOMException(
                                'The operation was aborted.',
                                'AbortError',
                            ),
                        );
                    });
                });
            },
        );

        const request = apiFetch('/api/workspaces', {
            signal: controller.signal,
        });
        controller.abort();

        expect(receivedSignal).toBe(controller.signal);
        await expect(request).rejects.toMatchObject({
            name: 'ApiError',
            status: 0,
            code: 'INTERNAL_ERROR',
        });
        // Callers with a signal use this flag to ignore intentional cancellation.
        expect(controller.signal.aborted).toBe(true);
    });
});

describe('per-endpoint validators', () => {
    describe('isWorkspaceSummaryArray', () => {
        it('accepts an array of valid WorkspaceSummary-shaped objects', () => {
            expect(
                isWorkspaceSummaryArray([
                    {id: 'ws-1', name: 'alpha', sessionCount: 0, description: null, createdAt: '2026-10-06T10:00:00Z'},
                ]),
            ).toBe(true);
        });

        it('rejects a non-array success body', () => {
            expect(isWorkspaceSummaryArray({id: 'ws-1'})).toBe(false);
            expect(isWorkspaceSummaryArray(null)).toBe(false);
            expect(isWorkspaceSummaryArray('oops')).toBe(false);
        });

        it('rejects an array missing required string fields', () => {
            expect(isWorkspaceSummaryArray([{id: 'ws-1'}])).toBe(false);
            expect(isWorkspaceSummaryArray([{name: 'no-id'}])).toBe(false);
        });
    });

    it('rejects a success body that fails the provided shape validator', async () => {
        fetchMock.mockResolvedValueOnce(jsonResponse({id: 'ws-1', name: 'alpha'}));

        await expect(
            apiFetch('/api/workspaces', {validate: isWorkspaceSummaryArray}),
        ).rejects.toMatchObject({
            name: 'ApiError',
            status: 200,
            code: 'INTERNAL_ERROR',
            message: 'Malformed response body',
        });
    });

    describe('isSessionParseInfo', () => {
        function seedParserInfo(overrides: Partial<ParserInfo> = {}): ParserInfo {
            return {
                logFile: 'hotspot.log',
                mainClass: null,
                vmVersion: null,
                parserName: 'JITWatch',
                parserVersion: '1.7.0',
                logFormat: 'HotSpot LogCompilation',
                jdkMajorVersion: 21,
                baseTimestamp: 0,
                parseCompleted: true,
                headerLines: 0,
                classLoaderLines: 0,
                compilationLines: 10,
                assemblyLines: 40,
                totalClassifiedLines: 55,
                loggedClassLocations: [],
                configuredClassLocations: [],
                configuredSourceLocations: [],
                configurationWarnings: [],
                modelClasses: [],
                hasParseError: false,
                hiddenClassWarningNeeded: false,
                hiddenClassWarning: null,
                parseErrors: [],
                parserWarnings: [],
                parserMessages: [],
                ...overrides,
            };
        }

        function seedParseInfo(
            parserInfo: unknown = seedParserInfo(),
            overrides: Record<string, unknown> = {},
        ): unknown {
            return {sessionId: 'sess-1', sessionName: 'run', state: 'DONE', status: 'OK', parserInfo, ...overrides};
        }

        it('accepts a parserInfo carrying every list the report renders', () => {
            expect(isSessionParseInfo(seedParseInfo())).toBe(true);
        });

        it('accepts a valid response with a null status', () => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo(), {status: null}))).toBe(true);
        });

        it.each(['OK', 'WARN', 'ERROR'] as const)('accepts a valid response with status %s', (status) => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo(), {status}))).toBe(true);
        });

        it.each(['PENDING', 'RUNNING', 'DONE', 'FAILED'] as const)('accepts a valid response with state %s', (state) => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo(), {state, status: null}))).toBe(true);
        });

        it('rejects a response without status', () => {
            const broken = seedParseInfo() as Record<string, unknown>;
            delete broken.status;
            expect(isSessionParseInfo(broken)).toBe(false);
        });

        it.each(['ok', 'SUCCESS', 42, ''])('rejects an invalid status value (%s)', (status) => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo(), {status}))).toBe(false);
        });

        it('rejects a response without state', () => {
            const broken = seedParseInfo() as Record<string, unknown>;
            delete broken.state;
            expect(isSessionParseInfo(broken)).toBe(false);
        });

        it.each(['FINISHED', 'done', 7, null])('rejects an invalid state value (%s)', (state) => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo(), {state}))).toBe(false);
        });

        it('rejects a missing or non-object parserInfo', () => {
            expect(isSessionParseInfo({
                sessionId: 'sess-1',
                sessionName: 'run',
                state: 'DONE',
                status: null,
            })).toBe(false);
            expect(isSessionParseInfo(seedParseInfo('broken'))).toBe(false);
            expect(isSessionParseInfo(seedParseInfo([]))).toBe(false);
        });

        it.each([
            ['parseErrors'],
            ['parserWarnings'],
            ['parserMessages'],
            ['configurationWarnings'],
            ['modelClasses'],
            ['loggedClassLocations'],
            ['configuredClassLocations'],
            ['configuredSourceLocations'],
        ])('rejects a parserInfo without the %s list', (key) => {
            const parserInfo = seedParserInfo();
            delete (parserInfo as Record<string, unknown>)[key];
            expect(isSessionParseInfo(seedParseInfo(parserInfo))).toBe(false);
        });

        it('rejects a parserInfo whose lists contain non-string entries', () => {
            const withBadErrors = seedParserInfo({parseErrors: []});
            (withBadErrors.parseErrors as unknown[]).push(42);
            expect(isSessionParseInfo(seedParseInfo(withBadErrors))).toBe(false);

            const withBadClasses = seedParserInfo({modelClasses: []});
            (withBadClasses.modelClasses as unknown[]).push(null);
            expect(isSessionParseInfo(seedParseInfo(withBadClasses))).toBe(false);
        });

        it('rejects a parserInfo without the headline line counters', () => {
            const withoutTotal = seedParserInfo();
            delete (withoutTotal as Record<string, unknown>).totalClassifiedLines;
            expect(isSessionParseInfo(seedParseInfo(withoutTotal))).toBe(false);

            const withoutCompilation = seedParserInfo();
            delete (withoutCompilation as Record<string, unknown>).compilationLines;
            expect(isSessionParseInfo(seedParseInfo(withoutCompilation))).toBe(false);
        });

        it.each([
            ['parseCompleted'],
            ['hasParseError'],
            ['hiddenClassWarningNeeded'],
        ])('rejects a parserInfo without the %s flag (selects rendered variants)', (key) => {
            const parserInfo = seedParserInfo();
            delete (parserInfo as Record<string, unknown>)[key];
            expect(isSessionParseInfo(seedParseInfo(parserInfo))).toBe(false);
        });

        it.each([
            ['parseCompleted', 'yes'],
            ['headerLines', 'many'],
            ['jdkMajorVersion', '21'],
            ['parserName', 42],
        ])('rejects a parserInfo with a wrong primitive type for %s', (key, wrongValue) => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo({[key]: wrongValue} as Partial<ParserInfo>))))
                .toBe(false);
        });

        it('accepts nullable metadata fields with valid null values', () => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo({
                logFile: null,
                mainClass: null,
                vmVersion: null,
                hiddenClassWarning: null,
            })))).toBe(true);
        });

        it('rejects nullable metadata fields holding wrong types', () => {
            expect(isSessionParseInfo(seedParseInfo(seedParserInfo({logFile: 42} as unknown as Partial<ParserInfo>))))
                .toBe(false);
            expect(isSessionParseInfo(
                seedParseInfo(seedParserInfo({hiddenClassWarning: 7} as unknown as Partial<ParserInfo>))),
            ).toBe(false);
        });

        it('rejects a wrapper with wrong primitive types', () => {
            expect(isSessionParseInfo({
                sessionId: 1,
                sessionName: 'run',
                state: 'DONE',
                status: null,
                parserInfo: seedParserInfo(),
            })).toBe(false);
            expect(isSessionParseInfo({
                sessionId: 'sess-1',
                sessionName: 5,
                state: 'DONE',
                status: null,
                parserInfo: seedParserInfo(),
            })).toBe(false);
        });
    });

    describe('isCompiledMethodsReport', () => {
        function seedCompilation(overrides: Record<string, unknown> = {}): Record<string, unknown> {
            return {
                compileId: '1',
                compiler: 'c2',
                level: 4,
                queuedSeconds: 1,
                startSeconds: 1.5,
                emitSeconds: 2,
                nativeSize: 1024,
                emitted: true,
                failed: false,
                unfinished: false,
                osr: false,
                c2n: false,
                lifecycle: {invalidationCount: 0, deoptReasons: []},
                ...overrides,
            };
        }

        function seedMethod(overrides: Record<string, unknown> = {}): Record<string, unknown> {
            return {
                memberSignature: 'com.demo.Test.run',
                memberName: 'run',
                classSignature: 'com.demo.Test',
                paramTypeNames: ['long'],
                constructor: false,
                compilationCount: 1,
                emittedCount: 1,
                lastEmitSeconds: 2,
                compilations: [seedCompilation()],
                ...overrides,
            };
        }

        function seedReport(overrides: Record<string, unknown> = {}): unknown {
            return {
                compiledMemberCount: 1,
                compilationCount: 1,
                emittedCount: 1,
                failedCount: 0,
                unfinishedCount: 0,
                c1Count: 0,
                c2Count: 1,
                c2nCount: 0,
                osrCount: 0,
                nativeBytesKnown: 1024,
                unknownNativeSizeCount: 0,
                warnings: [],
                methods: [seedMethod()],
                ...overrides,
            };
        }

        it('accepts a complete report with method and compilation structures', () => {
            expect(isCompiledMethodsReport(seedReport())).toBe(true);
        });

        it.each([
            ['compiledMemberCount'],
            ['emittedCount'],
            ['failedCount'],
            ['unfinishedCount'],
            ['c1Count'],
            ['c2Count'],
            ['c2nCount'],
            ['osrCount'],
            ['nativeBytesKnown'],
            ['unknownNativeSizeCount'],
        ])('rejects a report without the consumed %s counter', (key) => {
            const broken = seedReport() as Record<string, unknown>;
            delete broken[key];
            expect(isCompiledMethodsReport(broken)).toBe(false);
        });

        it('rejects a report with wrong primitive types for consumed counters', () => {
            expect(isCompiledMethodsReport(seedReport({compilationCount: '1'}))).toBe(false);
            expect(isCompiledMethodsReport(seedReport({c2Count: null}))).toBe(false);
        });

        it('rejects a report without the warnings list', () => {
            const broken = seedReport() as Record<string, unknown>;
            delete broken.warnings;
            expect(isCompiledMethodsReport(broken)).toBe(false);
            expect(isCompiledMethodsReport(seedReport({warnings: 'none'}))).toBe(false);
        });

        it('rejects a method missing consumed identity or counter fields', () => {
            const noName = seedMethod() as Record<string, unknown>;
            delete noName.memberName;
            expect(isCompiledMethodsReport(seedReport({methods: [noName]}))).toBe(false);

            const noCount = seedMethod() as Record<string, unknown>;
            delete noCount.compilationCount;
            expect(isCompiledMethodsReport(seedReport({methods: [noCount]}))).toBe(false);
        });

        it('rejects a method with wrong types for identity fields', () => {
            expect(isCompiledMethodsReport(seedReport({methods: [seedMethod({memberName: 5})]}))).toBe(false);
            expect(isCompiledMethodsReport(seedReport({methods: [seedMethod({classSignature: 9})]}))).toBe(false);
        });

        it('accepts nullable method fields with valid null values', () => {
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({classSignature: null, paramTypeNames: null, lastEmitSeconds: null})],
            }))).toBe(true);
        });

        it('rejects a paramTypeNames list with non-string entries', () => {
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({paramTypeNames: ['long', 7]})],
            }))).toBe(false);
        });

        it('rejects a compilation entry missing consumed fields or nested lifecycle', () => {
            const noId = seedCompilation() as Record<string, unknown>;
            delete noId.compileId;
            expect(isCompiledMethodsReport(seedReport({methods: [seedMethod({compilations: [noId]})]}))).toBe(false);

            const noLifecycle = seedCompilation() as Record<string, unknown>;
            delete noLifecycle.lifecycle;
            expect(isCompiledMethodsReport(seedReport({methods: [seedMethod({compilations: [noLifecycle]})]})))
                .toBe(false);
        });

        it('rejects a compilation entry with wrong types for flags or timestamps', () => {
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({compilations: [seedCompilation({emitted: 'yes'})]})],
            }))).toBe(false);
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({compilations: [seedCompilation({emitSeconds: 'later'})]})],
            }))).toBe(false);
        });

        it('rejects a compilation lifecycle with wrong shape or invalid nested arrays', () => {
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({compilations: [seedCompilation({lifecycle: {invalidationCount: 0}})]})],
            }))).toBe(false);
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({
                    compilations: [seedCompilation({
                        lifecycle: {invalidationCount: 'none', deoptReasons: []},
                    })]
                })],
            }))).toBe(false);
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({
                    compilations: [seedCompilation({
                        lifecycle: {invalidationCount: 0, deoptReasons: [1]},
                    })]
                })],
            }))).toBe(false);
        });

        it('accepts nullable compilation fields with valid null values', () => {
            expect(isCompiledMethodsReport(seedReport({
                methods: [seedMethod({
                    compilations: [seedCompilation({
                        compiler: null,
                        level: null,
                        queuedSeconds: null,
                        startSeconds: null,
                        emitSeconds: null,
                        nativeSize: null,
                    })]
                })],
            }))).toBe(true);
        });
    });
});
