import type {ReactNode} from 'react';
import {act, cleanup, renderHook, waitFor} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {Session} from '@/lib/api/types.ts';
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

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

let loaderRuns = 0;
let router!: ReturnType<typeof createMemoryRouter>;
const childrenRef: { current: ReactNode } = {current: null};

/**
 * The hook revalidates the active loaders after mutations; a counting loader
 * makes the revalidation observable without a full route tree.
 */
async function setup() {
    loaderRuns = 0;
    const wrapper = ({children}: { children: ReactNode }) => {
        childrenRef.current = children;
        router ??= createMemoryRouter(
            [{
                path: '*',
                loader: () => {
                    loaderRuns += 1;
                    return null;
                },
                Component: () => childrenRef.current,
                HydrateFallback: () => null,
            }],
            {initialEntries: ['/x']},
        );
        return <RouterProvider router={router}/>;
    };
    const hook = renderHook(() => useSessionActions({workspaceId}), {wrapper});
    // Router initialization (and the counting loader) resolves asynchronously.
    await act(async () => {
    });
    return {...hook, baselineRuns: loaderRuns};
}

beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    router = undefined as unknown as ReturnType<typeof createMemoryRouter>;
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('useSessionActions — create-and-upload flow', () => {
    it('submits one multipart POST and revalidates the loaders', async () => {
        fetchMock.mockResolvedValue(jsonResponse(createdSession(), 201));
        const {result} = await setup();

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

        // No optimistic update: the list is refreshed by revalidating.
        expect(loaderRuns).toBe(2);

        expect(toastAddMock).toHaveBeenCalledWith({
            type: 'success',
            title: 'Session uploaded',
            description: 'run.log was uploaded and parsed successfully.',
        });
        expect(result.current.isSubmitting).toBe(false);
    });

    it('falls back to the file name for the multipart name part when the form name is blank', async () => {
        fetchMock.mockResolvedValue(jsonResponse(createdSession({name: 'run.log'}), 201));
        const {result} = await setup();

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
        const {result} = await setup();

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
        const {result} = await setup();

        await act(async () => {
            await result.current.handleCreateSubmit({name: 'run', file, config: {includeJdkSources: true}});
        });

        const form = fetchMock.mock.calls[0][1].body as FormData;
        expect(form.get('includeJdkSources')).toBe('true');
    });

    it('422 INVALID_LOG failure: error toast and revalidation to pick up the FAILED row', async () => {
        fetchMock.mockResolvedValue(
            jsonResponse({code: 'INVALID_LOG', message: 'not a hotspot log'}, 422),
        );
        const {result} = await setup();

        await act(async () => {
            await result.current.handleCreateSubmit({name: 'run', file, config: {}});
        });

        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock.mock.calls[0][0]).toBe(createSessionUrl);
        // No optimistic insert: the session (if any) is reconciled via revalidation.
        expect(loaderRuns).toBe(2);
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
        const {result} = await setup();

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
