import {type ReactElement, useState} from 'react';
import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {SessionSummary} from '@/lib/api';
import SessionTable from '../../features/sessions/SessionTable.tsx';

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
        state: 'DONE' as const,
        status: 'OK' as const,
        ...overrides,
    };
}

function renderInRouter(ui: ReactElement) {
    return render(<MemoryRouter>{ui}</MemoryRouter>);
}

function StatefulPage({
                          initialSessions,
                          workspaceId = 'ws-1',
                      }: {
    initialSessions: SessionSummary[];
    workspaceId?: string;
}) {
    const [sessions, setSessions] = useState<SessionSummary[]>(initialSessions);
    return (
        <SessionTable
            workspaceId={workspaceId}
            sessions={sessions}
            onSessionsChange={setSessions}
            onOpenSession={vi.fn()}
        />
    );
}

beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('SessionTable — initial load transitions', () => {
    it('shows loading while the initial request is pending', () => {
        fetchMock.mockImplementation(
            () => new Promise<Response>(() => {/* never resolve */
            }),
        );
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(screen.getByText(/loading sessions/i)).not.toBeNull();
        expect(screen.queryByText('No sessions yet')).toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
    });

    it('renders rows after a successful response', async () => {
        fetchMock.mockResolvedValue(jsonResponse([seedSession()]));
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(screen.queryByText(/loading sessions/i)).toBeNull();
        expect(screen.getByRole('table', {name: 'Sessions'})).not.toBeNull();
    });

    it('renders the five-column header without Loaded At, and state-derived diagnostics', async () => {
        fetchMock.mockResolvedValue(
            jsonResponse([
                seedSession(),
                seedSession({id: 'sess-2', name: 'failed-one', state: 'FAILED', status: null}),
            ]),
        );
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByText('session-one')).not.toBeNull();
        for (const header of ['Name', 'State', 'Status', 'Diagnostics', 'Actions']) {
            expect(screen.getByRole('columnheader', {name: header})).not.toBeNull();
        }
        // The Loaded-At timestamp column is gone.
        expect(screen.queryByRole('columnheader', {name: /loaded/i})).toBeNull();

        // Diagnostics are derived from state/status only.
        expect(screen.getByText('Clean compilation log parse.')).not.toBeNull();
        expect(screen.getByText('Session processing failed.')).not.toBeNull();
    });

    it('shows empty state after loading an empty list', async () => {
        fetchMock.mockResolvedValue(jsonResponse([]));
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByText('No sessions yet')).not.toBeNull();
        expect(screen.queryByText(/loading sessions/i)).toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
    });

    it('shows the error panel when the initial request fails', async () => {
        fetchMock.mockResolvedValue(
            jsonResponse({code: 'STORAGE_ERROR', message: 'store unavailable'}, 500),
        );
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('Failed to load sessions');
        expect(alert.textContent).toContain('store unavailable (HTTP 500)');
        expect(screen.queryByText('No sessions yet')).toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
        expect(screen.getByRole('button', {name: /retry/i})).not.toBeNull();
        expect(screen.getByRole('button', {name: /back to workspaces/i})).not.toBeNull();
    });

    it('retries successfully after a failure', async () => {
        let calls = 0;
        fetchMock.mockImplementation(() => {
            calls += 1;
            if (calls === 1) {
                return Promise.resolve(
                    jsonResponse({code: 'STORAGE_ERROR', message: 'store unavailable'}, 500),
                );
            }
            return Promise.resolve(jsonResponse([seedSession()]));
        });
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByRole('alert')).not.toBeNull();
        fireEvent.click(screen.getByRole('button', {name: /retry/i}));

        // Mid-retry: loading shows, alert hides.
        expect(screen.getByText(/loading sessions/i)).not.toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();

        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByRole('table', {name: 'Sessions'})).not.toBeNull();
    });
});

describe('SessionTable — navigation-triggered reloads', () => {
    it('navigation to a new workspace transitions back to loading then shows new data', async () => {
        let resolveWs1!: (r: Response) => void;
        let resolveWs2!: (r: Response) => void;
        const requests: Record<string, ((r: Response) => void)[]> = {
            'ws-1': [],
            'ws-2': [],
        };
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            const wsId = url.includes('/ws-2/') ? 'ws-2' : 'ws-1';
            return new Promise<Response>((resolve) => {
                const queue = requests[wsId];
                queue.push(resolve);
                if (wsId === 'ws-1' && queue.length === 1) resolveWs1 = resolve;
                if (wsId === 'ws-2' && queue.length === 1) resolveWs2 = resolve;
            });
        });

        const {rerender} = renderInRouter(
            <StatefulPage initialSessions={[]} workspaceId="ws-1"/>,
        );
        resolveWs1(jsonResponse([seedSession()]));
        expect(await screen.findByText('session-one')).not.toBeNull();

        // Navigate to ws-2 — parent remounts StatefulPage with new workspaceId.
        rerender(
            <MemoryRouter>
                <StatefulPage initialSessions={[]} workspaceId="ws-2"/>
            </MemoryRouter>,
        );

        // During load for ws-2, old ws-1 rows must not leak and loading must show.
        await waitFor(() =>
            expect(screen.getByText(/loading sessions/i)).not.toBeNull(),
        );
        expect(screen.queryByText('session-one')).toBeNull();

        resolveWs2(jsonResponse([seedSession({id: 'sess-2', name: 'session-two'})]));
        expect(await screen.findByText('session-two')).not.toBeNull();
        expect(screen.queryByText('session-one')).toBeNull();
        expect(screen.queryByText(/loading sessions/i)).toBeNull();
    });
});

describe('SessionTable — filter states', () => {
    it('filter with no matches shows "No sessions found." and not the empty state', async () => {
        fetchMock.mockResolvedValue(jsonResponse([seedSession()]));
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByText('session-one')).not.toBeNull();

        fireEvent.change(screen.getByLabelText(/filter sessions/i), {
            target: {value: 'does-not-match'},
        });

        await waitFor(() => expect(screen.queryByText('session-one')).toBeNull());
        expect(screen.getByText('No sessions found.')).not.toBeNull();
        expect(screen.queryByText('No sessions yet')).toBeNull();
    });

    it('clearing the filter restores previously-hidden rows', async () => {
        fetchMock.mockResolvedValue(
            jsonResponse([seedSession(), seedSession({id: 'sess-2', name: 'session-two'})]),
        );
        renderInRouter(<StatefulPage initialSessions={[]}/>);

        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(screen.getByText('session-two')).not.toBeNull();

        const filter = screen.getByLabelText(/filter sessions/i) as HTMLInputElement;
        fireEvent.change(filter, {target: {value: 'session-two'}});
        await waitFor(() => expect(screen.queryByText('session-one')).toBeNull());
        expect(screen.getByText('session-two')).not.toBeNull();

        fireEvent.change(filter, {target: {value: 'nothing-matches'}});
        await waitFor(() => expect(screen.getByText('No sessions found.')).not.toBeNull());

        fireEvent.change(filter, {target: {value: ''}});
        await waitFor(() => {
            expect(screen.getByText('session-one')).not.toBeNull();
            expect(screen.getByText('session-two')).not.toBeNull();
        });
        expect(screen.queryByText('No sessions found.')).toBeNull();
    });
});
