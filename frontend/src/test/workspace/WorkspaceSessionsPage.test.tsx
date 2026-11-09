import {type ReactElement, useState} from 'react';
import {cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {MemoryRouter} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {Session, SessionSummary, WorkspaceSummary} from '@/lib/api';
import SessionTable from '../../features/sessions/SessionTable.tsx';
import {Toaster} from '../../components/ui/toast.tsx';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

type Routes = {
    sessions?: SessionSummary[];
    sessionsRequest?: (url: string) => Promise<Response>;
    /** Single multipart create-and-upload POST; resolves or pends. */
    create?: () => Response | Promise<Response>;
    remove?: () => Response;
};

let routes: Routes = {};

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

function StatefulPage({initialSessions}: { initialSessions: SessionSummary[] }) {
    const [sessions, setSessions] = useState(initialSessions);
    return (
        <SessionTable
            workspaceId={seedWorkspace().id}
            sessions={sessions}
            onSessionsChange={setSessions}
            onOpenSession={vi.fn()}
        />
    );
}

function renderWithToaster(ui: ReactElement) {
    return render(
        <MemoryRouter>
            <Toaster>{ui}</Toaster>
        </MemoryRouter>,
    );
}

beforeEach(() => {
    routes = {};
    fetchMock.mockReset();
    fetchMock.mockImplementation(
        (input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            const method = init?.method ?? 'GET';
            if (url.endsWith('/sessions') && method === 'POST') {
                return Promise.resolve(routes.create?.() ?? jsonResponse({}, 500));
            }
            if (method === 'DELETE') {
                return Promise.resolve(routes.remove?.() ?? new Response(null, {status: 204}));
            }
            if (url.endsWith('/sessions')) {
                return (
                    routes.sessionsRequest?.(url) ??
                    Promise.resolve(jsonResponse(routes.sessions ?? []))
                );
            }
            return Promise.resolve(
                jsonResponse({...seedWorkspace(), sessions: []}),
            );
        },
    );
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('session empty states', () => {
    it('shows the empty-session state when there are no sessions', async () => {
        renderWithToaster(
            <SessionTable
                workspaceId={seedWorkspace().id}
                sessions={[]}
                onSessionsChange={vi.fn()}
                onOpenSession={vi.fn()}
            />,
        );

        expect(await screen.findByText('No sessions yet')).not.toBeNull();
        expect(screen.getByRole('button', {name: 'New Session'})).not.toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
        expect(screen.queryByText('No sessions found.')).toBeNull();
        expect(screen.queryByText('Loading Sessions...')).toBeNull();
    });

    it('shows a no-results message when the filter excludes every session', async () => {
        renderWithToaster(
            <SessionTable
                workspaceId={seedWorkspace().id}
                sessions={[seedSession()]}
                onSessionsChange={vi.fn()}
                onOpenSession={vi.fn()}
            />,
        );

        // Wait for the initial load to settle so the loading status panel is
        // gone before the filter's own role=status element is queried.
        expect(await screen.findByText('session-one')).not.toBeNull();

        fireEvent.change(screen.getByLabelText('Filter sessions'), {
            target: {value: 'does-not-exist'},
        });

        const status = screen.getByRole('status');
        expect(status.textContent).toBe('No sessions found.');
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
        expect(screen.queryByText('No sessions yet')).toBeNull();
        expect(screen.queryByText('session-one')).toBeNull();
    });
});

describe('session loading', () => {
    it('shows loading before the backend responds, then the empty state', async () => {
        let resolveSessions!: (response: Response) => void;
        routes = {
            sessionsRequest: () =>
                new Promise<Response>((resolve) => {
                    resolveSessions = resolve;
                }),
        };
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        expect(screen.getByText('Loading Sessions...')).not.toBeNull();
        expect(screen.queryByText('No sessions yet')).toBeNull();

        resolveSessions(jsonResponse([]));

        expect(await screen.findByText('No sessions yet')).not.toBeNull();
    });

    it('renders sessions returned by the backend', async () => {
        routes = {sessions: [seedSession()]};
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByText('session-one')).not.toBeNull();
    });

    it('hides cached sessions when a refresh fails', async () => {
        routes = {
            sessionsRequest: () =>
                Promise.resolve(jsonResponse(
                    {code: 'STORAGE_ERROR', message: 'store unavailable'},
                    500,
                )),
        };
        renderWithToaster(<StatefulPage initialSessions={[seedSession()]}/>);

        expect(await screen.findByRole('alert')).not.toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
        expect(screen.queryByText('session-one')).toBeNull();
    });

    it('shows an error instead of sessions when the request fails', async () => {
        routes = {
            sessionsRequest: () =>
                Promise.resolve(
                    jsonResponse(
                        {code: 'STORAGE_ERROR', message: 'store unavailable'},
                        500,
                    ),
                ),
        };
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain(
            'Failed to load sessions: store unavailable (HTTP 500)',
        );
        expect(screen.queryByText('No sessions yet')).toBeNull();
        expect(screen.queryByText('Loading Sessions...')).toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    });

    it('hides row actions while the list is loading, then enables them once loaded', async () => {
        let resolveSessions!: (response: Response) => void;
        routes = {
            sessionsRequest: () =>
                new Promise<Response>((resolve) => {
                    resolveSessions = resolve;
                }),
        };
        renderWithToaster(<StatefulPage initialSessions={[seedSession()]}/>);

        // The toolbar action stays available, but the table (with its row
        // action buttons) is hidden entirely while the list is loading.
        expect(
            screen.getByRole('button', {name: 'New Session'}),
        ).toHaveProperty('disabled', false);
        expect(
            screen.queryByRole('button', {name: 'Open session session-one'}),
        ).toBeNull();
        expect(
            screen.queryByRole('button', {name: 'Delete session session-one'}),
        ).toBeNull();

        resolveSessions(jsonResponse([seedSession()]));

        await waitFor(() =>
            expect(
                screen.getByRole('button', {
                    name: 'Delete session session-one',
                }),
            ).toHaveProperty('disabled', false),
        );
        expect(
            screen.getByRole('button', {name: 'New Session'}),
        ).toHaveProperty('disabled', false);
        expect(
            screen.getByRole('button', {
                name: 'Open session session-one',
            }),
        ).toHaveProperty('disabled', false);
    });

    it('ignores a superseded request after the workspace changes', async () => {
        let resolveOld!: (response: Response) => void;
        let resolveNew!: (response: Response) => void;
        routes = {
            sessionsRequest: (url) =>
                url.includes('/ws-1/')
                    ? new Promise<Response>((resolve) => {
                        resolveOld = resolve;
                    })
                    : new Promise<Response>((resolve) => {
                        resolveNew = resolve;
                    }),
        };
        const oldSessions = [
            {...seedSession(), id: 'sess-old', name: 'session-old'},
        ];
        const newSessions = [
            {...seedSession(), id: 'sess-new', name: 'session-new'},
        ];
        const onSessionsChange = vi.fn();
        const {rerender} = renderWithToaster(
            <SessionTable
                workspaceId={seedWorkspace().id}
                sessions={[]}
                onSessionsChange={onSessionsChange}
                onOpenSession={vi.fn()}
            />,
        );

        rerender(
            <MemoryRouter>
                <Toaster>
                    <SessionTable
                        workspaceId="ws-2"
                        sessions={[]}
                        onSessionsChange={onSessionsChange}
                        onOpenSession={vi.fn()}
                    />
                </Toaster>
            </MemoryRouter>,
        );

        expect(
            fetchMock.mock.calls.some(([url]) =>
                String(url).includes('/workspaces/ws-2/sessions'),
            ),
        ).toBe(true);

        resolveNew(jsonResponse(newSessions));
        await waitFor(() =>
            expect(onSessionsChange).toHaveBeenCalledWith(newSessions),
        );

        resolveOld(jsonResponse(oldSessions));
        await new Promise((resolve) => setTimeout(resolve, 0));

        expect(onSessionsChange).toHaveBeenCalledTimes(1);
        expect(onSessionsChange).not.toHaveBeenCalledWith(oldSessions);
    });

    it('does not show an error for a request aborted by navigation', async () => {
        let rejectOld!: (reason: unknown) => void;
        routes = {
            sessionsRequest: (url) =>
                url.includes('/ws-1/')
                    ? new Promise<Response>((_, reject) => {
                        rejectOld = reject;
                    })
                    : new Promise<Response>(() => {
                    }),
        };
        const {rerender} = renderWithToaster(
            <SessionTable
                workspaceId={seedWorkspace().id}
                sessions={[]}
                onSessionsChange={vi.fn()}
                onOpenSession={vi.fn()}
            />,
        );

        rerender(
            <MemoryRouter>
                <Toaster>
                    <SessionTable
                        workspaceId="ws-2"
                        sessions={[]}
                        onSessionsChange={vi.fn()}
                        onOpenSession={vi.fn()}
                    />
                </Toaster>
            </MemoryRouter>,
        );

        rejectOld(new Error('request aborted'));
        await new Promise((resolve) => setTimeout(resolve, 0));

        expect(screen.getByText('Loading Sessions...')).not.toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
    });
});

describe('session writes', () => {
    it('shows an error and adds no row when creation fails', async () => {
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        await waitFor(() =>
            expect(
                screen.getByRole('button', {name: 'New Session'}),
            ).toHaveProperty('disabled', false),
        );
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'broken-session'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'broken-session.log')]}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        const alert = await screen.findByText('Failed to create session');
        expect(alert).not.toBeNull();
        expect(screen.queryByText('broken-session')).toBeNull();
    });

    it('adds a row when creation succeeds', async () => {
        routes = {
            sessions: [],
            create: () =>
                jsonResponse(seedSessionDetail({name: 'fresh-run'}), 201),
        };
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        await waitFor(() =>
            expect(
                screen.getByRole('button', {name: 'New Session'}),
            ).toHaveProperty('disabled', false),
        );
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'fresh-run'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'fresh-run.log')]}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        await waitFor(() =>
            expect(
                within(
                    screen.getByRole('table', {name: 'Sessions'}),
                ).getByText('fresh-run'),
            ).not.toBeNull(),
        );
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

    it('surfaces an error toast and reconciles the FAILED row after a failed creation', async () => {
        // A 422 INVALID_LOG means the server created a FAILED session row; the
        // error path reloads the list, which then returns that reconciled row.
        const failedOnServer: SessionSummary = {
            id: 'sess-bad',
            name: 'bad-run',
            state: 'FAILED',
            status: 'ERROR',
        };
        let listCallCount = 0;
        routes = {
            sessionsRequest: () => {
                listCallCount += 1;
                // Initial list is empty; post-failure reload returns the failed row.
                return Promise.resolve(jsonResponse(listCallCount === 1 ? [] : [failedOnServer]));
            },
            create: () =>
                jsonResponse(
                    {code: 'INVALID_LOG', message: 'not a compilation log'},
                    422,
                ),
        };
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'New Session'})).toHaveProperty('disabled', false),
        );
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'bad-run'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'bad.log')]}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        // Error toast surfaces and the FAILED session row appears after the reload.
        const errorTitle = await screen.findByText('Failed to create session');
        expect(errorTitle).not.toBeNull();
        expect(await screen.findByText('bad-run')).not.toBeNull();
    });

    it('keeps the create dialog in its pending state while the create request is in flight', async () => {
        let resolveCreate!: (response: Response) => void;
        routes = {
            sessions: [],
            create: () =>
                new Promise<Response>((resolve) => {
                    resolveCreate = resolve;
                }),
        };
        renderWithToaster(<StatefulPage initialSessions={[]}/>);

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'New Session'})).toHaveProperty('disabled', false),
        );
        fireEvent.click(screen.getByRole('button', {name: 'New Session'}));
        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'fresh-run'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'run.log')]}},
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

    it('removes the deleted row without refetching the session list', async () => {
        routes = {sessions: [seedSession()]};
        renderWithToaster(<StatefulPage initialSessions={[seedSession()]}/>);

        await waitFor(() =>
            expect(
                screen.getByRole('button', {
                    name: 'Delete session session-one',
                }),
            ).toHaveProperty('disabled', false),
        );

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Delete session session-one',
            }),
        );
        fireEvent.click(screen.getByRole('button', {name: 'Delete Session'}));

        expect(
            await screen.findByText('No sessions yet'),
        ).not.toBeNull();
        const sessionListGets = fetchMock.mock.calls.filter(
            ([url, init]) =>
                String(url).endsWith('/workspaces/ws-1/sessions') &&
                (init?.method ?? 'GET') === 'GET',
        );
        expect(sessionListGets).toHaveLength(1);
    });

    it('keeps the remaining rows visible when a session is deleted', async () => {
        const sessions = [seedSession(), {...seedSession(), id: 'sess-2', name: 'session-two'}];
        routes = {sessions};
        renderWithToaster(<StatefulPage initialSessions={sessions}/>);

        await waitFor(() =>
            expect(
                screen.getByRole('button', {
                    name: 'Delete session session-one',
                }),
            ).toHaveProperty('disabled', false),
        );
        fireEvent.click(
            screen.getByRole('button', {
                name: 'Delete session session-one',
            }),
        );
        fireEvent.click(screen.getByRole('button', {name: 'Delete Session'}));

        expect(await screen.findByText('Session deleted'),).not.toBeNull();
        // The table stays mounted on the optimistic update: no reload spinner,
        // the surviving row is untouched, and no follow-up list GET fires.
        expect(screen.queryByText('Loading Sessions...')).toBeNull();
        expect(screen.getByText('session-two')).not.toBeNull();
        expect(
            screen.queryByRole('button', {name: 'Delete session session-one'}),
        ).toBeNull();
        const sessionListGets = fetchMock.mock.calls.filter(
            ([url, init]) =>
                String(url).endsWith('/workspaces/ws-1/sessions') &&
                (init?.method ?? 'GET') === 'GET',
        );
        expect(sessionListGets).toHaveLength(1);
    });

    it('keeps the row and reports an error when deletion fails', async () => {
        routes = {
            sessions: [seedSession()],
            remove: () => jsonResponse({}, 500),
        };
        renderWithToaster(<StatefulPage initialSessions={[seedSession()]}/>);

        await screen.findByText('session-one');
        await waitFor(() =>
            expect(
                screen.getByRole('button', {
                    name: 'Delete session session-one',
                }),
            ).toHaveProperty('disabled', false),
        );
        fireEvent.click(
            screen.getByRole('button', {
                name: 'Delete session session-one',
            }),
        );
        fireEvent.click(screen.getByRole('button', {name: 'Delete Session'}));

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('Failed to delete session');
        expect(screen.getByText('session-one')).not.toBeNull();
    });
});
