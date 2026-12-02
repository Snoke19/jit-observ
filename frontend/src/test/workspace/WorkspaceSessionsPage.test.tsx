import {cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {Session, SessionSummary, WorkspaceSummary} from '@/lib/api/types.ts';
import {appRoutes} from '@/app/router.tsx';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function seedWorkspace(overrides: Partial<WorkspaceSummary> = {}): WorkspaceSummary {
    return {
        id: 'ws-1',
        name: 'alpha',
        description: 'first workspace',
        createdAt: '2026-10-06T10:00:00Z',
        sessionCount: 1,
        ...overrides,
    };
}

function seedSession(): SessionSummary {
    return {
        id: 'sess-1',
        name: 'session-one',
        state: 'DONE',
        status: 'OK',
    };
}

function seedSessionDetail(overrides: Partial<Session> = {}): Session {
    return {
        id: 'sess-new',
        name: 'session-new',
        workspaceId: 'ws-1',
        state: 'DONE',
        status: 'OK',
        createdAt: '2026-10-06T10:00:00Z',
        reportSize: 128,
        done: true,
        ...overrides,
    };
}

type ListState = {
    sessions?: SessionSummary[];
    create?: () => Response | Promise<Response>;
    remove?: () => Response;
};

let listState: ListState = {};

/**
 * Renders the real sessions route (loader + SessionsPage + SessionTable) so
 * mutations exercise the actual invalidate-and-revalidate flow.
 */
function renderSessionsPage() {
    const router = createMemoryRouter(appRoutes(), {
        initialEntries: ['/workspaces/ws-1/sessions'],
    });
    // The app routes already provide the Toaster around the routed tree.
    render(<RouterProvider router={router}/>);
}

beforeEach(() => {
    listState = {};
    fetchMock.mockReset();
    fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        const method = init?.method ?? 'GET';
        if (url.endsWith('/api/workspaces')) {
            return Promise.resolve(jsonResponse([seedWorkspace()]));
        }
        if (url.endsWith('/api/workspaces/ws-1/sessions') && method === 'POST') {
            return Promise.resolve(listState.create?.() ?? jsonResponse({}, 500));
        }
        if (method === 'DELETE') {
            return Promise.resolve(listState.remove?.() ?? new Response(null, {status: 204}));
        }
        if (url.endsWith('/api/workspaces/ws-1/sessions')) {
            return Promise.resolve(jsonResponse({workspaceName: 'ws-1', sessions: listState.sessions ?? []}));
        }
        return Promise.resolve(jsonResponse({}, 404));
    });
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

function listGetCount(): number {
    return fetchMock.mock.calls.filter(
        ([url, init]) =>
            String(url).endsWith('/api/workspaces/ws-1/sessions') &&
            (init?.method ?? 'GET') === 'GET',
    ).length;
}

describe('session empty states', () => {
    it('shows the empty-session state when there are no sessions', async () => {
        renderSessionsPage();

        expect(await screen.findByText('No sessions yet')).not.toBeNull();
        expect(screen.getByRole('button', {name: 'New Session'})).not.toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
        expect(screen.queryByText('No sessions found.')).toBeNull();
    });
});

describe('session writes', () => {
    it('keeps the create dialog open with the error and adds no row when creation fails', async () => {
        renderSessionsPage();

        await screen.findByText('No sessions yet');
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        await screen.findByRole('dialog', {name: 'Create New Session'});
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'broken-session'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'broken-session.log')]}},
        );
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));


        const dialog = await screen.findByRole('dialog', {name: 'Create New Session'});
        expect(within(dialog).getByText(/Failed to create session/)).not.toBeNull();
        const alerts = screen.queryAllByRole('alert');
        expect(alerts).toHaveLength(1);

        await waitFor(() => expect(screen.queryByText('broken-session')).toBeNull());
    });

    it('adds a row when creation succeeds', async () => {
        listState = {
            sessions: [],
            create: () => {
                // The revalidated list reflects the created session.
                listState.sessions = [{
                    id: 'sess-new',
                    name: 'fresh-run',
                    state: 'DONE',
                    status: 'OK',
                }];
                return jsonResponse(seedSessionDetail({name: 'fresh-run'}), 201);
            },
        };
        renderSessionsPage();

        await screen.findByText('No sessions yet');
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
        expect(screen.queryByRole('alert')).toBeNull();

        // Create-and-upload is a single multipart POST to the session list URL.
        const createCalls = fetchMock.mock.calls.filter(
            ([url, init]) =>
                String(url).endsWith('/workspaces/ws-1/sessions') &&
                init?.method === 'POST',
        );
        expect(createCalls).toHaveLength(1);
        expect(createCalls[0][1].body).toBeInstanceOf(FormData);
        const form = createCalls[0][1].body as FormData;
        expect(form.get('name')).toBe('fresh-run');
        expect(form.get('log')).toBeInstanceOf(File);
    });

    it('shows the error in the dialog and reconciles the FAILED row after a failed creation', async () => {
        // A 422 INVALID_LOG means the server created a FAILED session row; the
        // error path revalidates the list, which then returns that reconciled row.
        const failedOnServer: SessionSummary = {
            id: 'sess-bad',
            name: 'bad-run',
            state: 'FAILED',
            status: 'ERROR',
        };
        let listCallCount = 0;
        listState = {
            create: () =>
                jsonResponse(
                    {code: 'INVALID_LOG', message: 'not a compilation log'},
                    422,
                ),
        };
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            const method = init?.method ?? 'GET';
            if (url.endsWith('/api/workspaces')) {
                return Promise.resolve(jsonResponse([seedWorkspace()]));
            }
            if (url.endsWith('/api/workspaces/ws-1/sessions') && method === 'POST') {
                return Promise.resolve(listState.create?.() ?? jsonResponse({}, 500));
            }
            if (url.endsWith('/api/workspaces/ws-1/sessions')) {
                listCallCount += 1;
                // Initial list is empty; post-failure revalidation returns the failed row.
                return Promise.resolve(jsonResponse({
                    workspaceName: 'ws-1',
                    sessions: listCallCount === 1 ? [] : [failedOnServer],
                }));
            }
            return Promise.resolve(jsonResponse({}, 404));
        });
        renderSessionsPage();

        await screen.findByText('No sessions yet');
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        await screen.findByRole('dialog', {name: 'Create New Session'});
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'bad-run'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'bad.log')]}},
        );
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));


        const dialog = await screen.findByRole('dialog', {name: 'Create New Session'});
        expect(within(dialog).getByText(/Failed to create session/)).not.toBeNull();
        expect(await screen.findByText('bad-run')).not.toBeNull();
    });

    it('keeps the create dialog in its pending state while the create request is in flight', async () => {
        let resolveCreate!: (response: Response) => void;
        listState = {
            sessions: [],
            create: () =>
                new Promise<Response>((resolve) => {
                    resolveCreate = (response: Response) => {
                        listState.sessions = [{
                            id: 'sess-new',
                            name: 'fresh-run',
                            state: 'DONE',
                            status: 'OK',
                        }];
                        resolve(response);
                    };
                }),
        };
        renderSessionsPage();

        await screen.findByText('No sessions yet');
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        await screen.findByRole('dialog', {name: 'Create New Session'});
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'fresh-run'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'run.log')]}},
        );
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        // Dialog stays open, submit button shows pending state, inputs disabled.
        const dialog = await screen.findByRole('dialog', {name: 'Create New Session'});
        // The selected file name is shown via the field description's title attribute.
        const fileHint = within(dialog).getByTitle('run.log');
        expect(fileHint).not.toBeNull();
        expect(
            within(dialog).getByRole('button', {name: 'Creating session...'}),
        ).toHaveProperty('disabled', true);
        expect(within(dialog).getByLabelText(/session name/i)).toHaveProperty('disabled', true);
        expect(document.querySelector('#session-log-file-input')).toHaveProperty('disabled', true);

        resolveCreate(
            jsonResponse(
                seedSessionDetail({id: 'sess-new', name: 'fresh-run', done: true}),
                201,
            ),
        );

        await waitFor(() =>
            expect(screen.queryByRole('dialog', {name: 'Create New Session'})).toBeNull(),
        );
        expect(await screen.findByText('fresh-run')).not.toBeNull();
    });

    it('removes the deleted row by revalidating the list', async () => {
        listState = {sessions: [seedSession()]};
        renderSessionsPage();

        await screen.findByText('session-one');
        const initialGets = listGetCount();
        expect(initialGets).toBe(1);

        fireEvent.click(
            screen.getByRole('button', {name: 'Delete session session-one'}),
        );
        fireEvent.click(await screen.findByRole('button', {name: 'Delete Session'}));

        // The delete revalidates: the refetched list is empty.
        listState = {sessions: []};
        expect(await screen.findByText('No sessions yet')).not.toBeNull();
        expect(listGetCount()).toBe(2);
    });

    it('keeps the remaining rows visible when a session is deleted', async () => {
        listState = {sessions: [seedSession(), {...seedSession(), id: 'sess-2', name: 'session-two'}]};
        renderSessionsPage();

        await screen.findByText('session-one');
        fireEvent.click(
            screen.getByRole('button', {name: 'Delete session session-one'}),
        );
        // The server no longer returns the deleted session.
        listState = {sessions: [{...seedSession(), id: 'sess-2', name: 'session-two'}]};
        fireEvent.click(await screen.findByRole('button', {name: 'Delete Session'}));

        expect(await screen.findByText('Session deleted')).not.toBeNull();
        // The revalidated list keeps the surviving row and drops the deleted one.
        await waitFor(() =>
            expect(screen.queryByRole('button', {name: 'Delete session session-one'})).toBeNull(),
        );
        expect(screen.getByText('session-two')).not.toBeNull();
    });

    it('keeps the row and reports an error when deletion fails', async () => {
        listState = {
            sessions: [seedSession()],
            remove: () => jsonResponse({}, 500),
        };
        renderSessionsPage();

        await screen.findByText('session-one');
        fireEvent.click(
            screen.getByRole('button', {name: 'Delete session session-one'}),
        );
        fireEvent.click(await screen.findByRole('button', {name: 'Delete Session'}));

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('Failed to delete session');
        expect(screen.getByText('session-one')).not.toBeNull();
    });
});
