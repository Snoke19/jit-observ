import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {Session, SessionSummary} from '@/lib/api';
import {useSessionActions} from '@/features/sessions/hooks/useSessionActions.tsx';

const {toastAddMock} = vi.hoisted(() => ({
    toastAddMock: vi.fn(),
}));

vi.mock('@/components/ui/toast.tsx', () => ({
    toast: {add: toastAddMock},
}));

const workspaceId = 'ws-1';
const createSessionUrl = `http://localhost:8080/api/workspaces/${workspaceId}/sessions`;

const fetchMock = vi.fn();

const file = new File(['log'], 'run.log', {type: 'text/plain'});

/** A finished session as returned by the synchronous create-and-upload POST. */
function createdSession(overrides: Partial<Session> = {}): Session {
    return {
        id: 'sess-new',
        name: 'run.log',
        workspaceId,
        state: 'DONE',
        status: 'OK',
        createdAt: '2026-11-08T10:00:00Z',
        reportSize: 42,
        done: true,
        ...overrides,
    };
}

/** The summary useSessionActions derives from the created session. */
function createdSummary(overrides: Partial<SessionSummary> = {}): SessionSummary {
    const session = createdSession(overrides);
    return {
        id: session.id,
        name: session.name,
        state: session.state,
        status: session.status,
    };
}

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function setup() {
    const onSessionsChange = vi.fn();
    const reload = vi.fn();
    const hook = renderHook(() =>
        useSessionActions({workspaceId, onSessionsChange, reload}),
    );
    return {onSessionsChange, reload, ...hook};
}

/** Applies the updater passed to onSessionsChange against a base list. */
function appliedSessions(
    onSessionsChange: ReturnType<typeof vi.fn>,
    previous: SessionSummary[] = [],
): SessionSummary[] {
    const updater = onSessionsChange.mock.calls[0][0] as
        | SessionSummary[]
        | ((prev: SessionSummary[]) => SessionSummary[]);
    return typeof updater === 'function' ? updater(previous) : updater;
}

beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('useSessionActions — create-and-upload flow', () => {
    it('submits one multipart POST and inserts the returned summary without reloading', async () => {
        fetchMock.mockResolvedValue(jsonResponse(createdSession(), 201));
        const {result, reload, onSessionsChange} = setup();

        await act(async () => {
            await result.current.handleCreateSubmit({name: 'run', file, config: {}});
        });

        // Exactly one request: the combined create-and-upload POST.
        expect(fetchMock).toHaveBeenCalledTimes(1);
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe(createSessionUrl);
        expect(init.method).toBe('POST');
        // Multipart body: no JSON content-type is set manually.
        expect((init.headers as Headers).get('content-type')).toBeNull();
        expect(init.body).toBeInstanceOf(FormData);
        const form = init.body as FormData;
        expect(form.get('name')).toBe('run');
        const logPart = form.get('log') as File;
        expect(logPart.name).toBe('run.log');
        // An empty config adds no parts beyond name and log.
        expect(form.has('projectDirectory')).toBe(false);
        expect(form.has('classLocations')).toBe(false);
        expect(form.has('includeJdkSources')).toBe(false);

        // The summary derived from the finished session is prepended.
        expect(onSessionsChange).toHaveBeenCalledTimes(1);
        expect(appliedSessions(onSessionsChange, [{id: 'sess-old'} as SessionSummary])).toEqual([
            createdSummary(),
            {id: 'sess-old'} as SessionSummary,
        ]);

        expect(toastAddMock).toHaveBeenCalledWith({
            type: 'success',
            title: 'Session uploaded',
            description: 'run.log was uploaded and parsed successfully.',
        });
        // Parsing completed inside the request; no reload is needed.
        expect(reload).not.toHaveBeenCalled();
        expect(result.current.isSubmitting).toBe(false);
    });

    it('falls back to the file name for the multipart name part when the form name is blank', async () => {
        fetchMock.mockResolvedValue(jsonResponse(createdSession({name: 'run.log'}), 201));
        const {result} = setup();

        await act(async () => {
            await result.current.handleCreateSubmit({name: '', file, config: {}});
        });

        const form = fetchMock.mock.calls[0][1].body as FormData;
        expect(form.get('name')).toBe('run.log');
        expect(toastAddMock).toHaveBeenCalledWith(
            expect.objectContaining({
                type: 'success',
                title: 'Session uploaded',
                description: 'run.log was uploaded and parsed successfully.',
            }),
        );
    });

    it('appends parsing configuration fields to the multipart body', async () => {
        fetchMock.mockResolvedValue(jsonResponse(createdSession(), 201));
        const {result} = setup();

        await act(async () => {
            await result.current.handleCreateSubmit({
                name: 'run',
                file,
                config: {
                    projectDirectory: '  /data/project  ',
                    classLocations: ['/data/classes', '   ', 'lib/app.jar'],
                    sourceLocations: [],
                    artifactsDirectory: '   ',
                    includeJdkSources: false,
                    jdkHome: '/usr/jdk',
                },
            });
        });

        const form = fetchMock.mock.calls[0][1].body as FormData;
        expect(form.get('projectDirectory')).toBe('/data/project');
        // List entries are trimmed and sent as repeated fields; blanks are dropped.
        expect(form.getAll('classLocations')).toEqual(['/data/classes', 'lib/app.jar']);
        // Empty lists and blank scalars mean "use the defaults" and are omitted.
        expect(form.has('sourceLocations')).toBe(false);
        expect(form.has('artifactsDirectory')).toBe(false);
        expect(form.get('includeJdkSources')).toBe('false');
        expect(form.get('jdkHome')).toBe('/usr/jdk');
    });

    it('sends includeJdkSources as the literal string true when enabled', async () => {
        fetchMock.mockResolvedValue(jsonResponse(createdSession(), 201));
        const {result} = setup();

        await act(async () => {
            await result.current.handleCreateSubmit({name: 'run', file, config: {includeJdkSources: true}});
        });

        const form = fetchMock.mock.calls[0][1].body as FormData;
        expect(form.get('includeJdkSources')).toBe('true');
    });

    it('422 INVALID_LOG failure: error toast, no insert, and reload to pick up the FAILED row', async () => {
        fetchMock.mockResolvedValue(
            jsonResponse({code: 'INVALID_LOG', message: 'not a hotspot log'}, 422),
        );
        const {result, reload, onSessionsChange} = setup();

        await act(async () => {
            await result.current.handleCreateSubmit({name: 'run', file, config: {}});
        });

        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls[0][0]).toBe(createSessionUrl);
        // No optimistic insert: the session (if any) is reconciled via reload.
        expect(onSessionsChange).not.toHaveBeenCalled();
        expect(reload).toHaveBeenCalledTimes(1);
        expect(toastAddMock).toHaveBeenCalledWith({
            type: 'error',
            title: 'Failed to create session',
            description: 'Failed: not a hotspot log (HTTP 422)',
        });
    });

    it('releases the submitting flag after a failed request', async () => {
        let rejectRequest!: (error: unknown) => void;
        fetchMock.mockReturnValueOnce(
            new Promise((_resolve, reject) => {
                rejectRequest = reject;
            }),
        );
        const {result} = setup();

        expect(result.current.isSubmitting).toBe(false);
        let pending!: Promise<void>;
        act(() => {
            pending = result.current.handleCreateSubmit({name: 'run', file, config: {}});
        });

        await waitFor(() => expect(result.current.isSubmitting).toBe(true));

        await act(async () => {
            rejectRequest(new Error('nope'));
            await pending;
        });
        expect(result.current.isSubmitting).toBe(false);
    });
});
