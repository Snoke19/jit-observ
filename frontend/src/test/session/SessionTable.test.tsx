import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {SessionSummary} from '@/lib/api/types.ts';
import SessionTable from '../../features/sessions/SessionTable.tsx';

function seedSession(overrides: Partial<SessionSummary> = {}): SessionSummary {
    return {
        id: 'sess-1',
        name: 'session-one',
        state: 'DONE' as const,
        status: 'OK' as const,
        ...overrides,
    };
}

// The table renders inside a data router because its mutation hooks use the
// router's revalidator.
function renderInRouter(ui: React.ReactElement) {
    const router = createMemoryRouter([{path: '*', Component: () => ui}], {initialEntries: ['/x']});
    return render(<RouterProvider router={router}/>);
}

function StatefulSessions({sessions}: { sessions: SessionSummary[] }) {
    return (
        <SessionTable
            workspaceId="ws-1"
            sessions={sessions}
            onOpenSession={vi.fn()}
        />
    );
}

afterEach(() => {
    cleanup();
});

// Data loading moved to the sessions route loader; loading, error and
// workspace-switch transitions are covered by src/test/routing.test.tsx.
describe('SessionTable — filter states', () => {
    it('filter with no matches shows the no-results state with a clear action', async () => {
        renderInRouter(<StatefulSessions sessions={[seedSession()]}/>);

        fireEvent.change(screen.getByLabelText(/filter sessions/i), {
            target: {value: 'does-not-match'},
        });

        await waitFor(() => expect(screen.queryByText('session-one')).toBeNull());
        expect(screen.getByText('No sessions match your filter.')).not.toBeNull();
        expect(screen.queryByText('No sessions yet')).toBeNull();
    });

    it('the no-results state offers a clear-filter action that restores the rows', async () => {
        renderInRouter(<StatefulSessions sessions={[seedSession()]}/>);

        fireEvent.change(screen.getByLabelText(/filter sessions/i), {
            target: {value: 'does-not-match'},
        });
        await waitFor(() => expect(screen.getByText('No sessions match your filter.')).not.toBeNull());

        fireEvent.click(screen.getByRole('button', {name: /Clear filter/i}));

        expect(await screen.findByText('session-one')).not.toBeNull();
        expect(screen.queryByText('No sessions match your filter.')).toBeNull();
        expect(screen.getByLabelText(/filter sessions/i)).toHaveProperty('value', '');
    });

    it('clearing the filter restores previously-hidden rows', async () => {
        renderInRouter(<StatefulSessions
            sessions={[seedSession(), seedSession({id: 'sess-2', name: 'session-two'})]}/>);

        expect(screen.getByText('session-one')).not.toBeNull();
        expect(screen.getByText('session-two')).not.toBeNull();

        const filter = screen.getByLabelText(/filter sessions/i) as HTMLInputElement;
        fireEvent.change(filter, {target: {value: 'session-two'}});
        await waitFor(() => expect(screen.queryByText('session-one')).toBeNull());
        expect(screen.getByText('session-two')).not.toBeNull();

        fireEvent.change(filter, {target: {value: 'nothing-matches'}});
        await waitFor(() => expect(screen.getByText('No sessions match your filter.')).not.toBeNull());

        fireEvent.change(filter, {target: {value: ''}});
        await waitFor(() => {
            expect(screen.getByText('session-one')).not.toBeNull();
            expect(screen.getByText('session-two')).not.toBeNull();
        });
        expect(screen.queryByText('No sessions match your filter.')).toBeNull();
    });

    it('keeps an empty list on the empty state, not the no-results state', () => {
        renderInRouter(<StatefulSessions sessions={[]}/>);

        expect(screen.getByText('No sessions yet')).not.toBeNull();
        expect(screen.queryByText('No sessions match your filter.')).toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
    });
});

describe('SessionTable — background revalidation', () => {
    it('keeps the rows visible and marks the refresh instead of replacing the table', () => {
        renderInRouter(
            <SessionTable
                workspaceId="ws-1"
                sessions={[seedSession()]}
                refreshing
                onOpenSession={vi.fn()}
            />,
        );

        // Background revalidation preserves the rendered data.
        expect(screen.getByText('session-one')).not.toBeNull();
        expect(screen.getByRole('table', {name: 'Sessions'})).not.toBeNull();
        expect(screen.getByRole('status', {name: 'Refreshing list'})).not.toBeNull();
    });

    it('shows no refresh indicator while the list is idle', () => {
        renderInRouter(
            <SessionTable
                workspaceId="ws-1"
                sessions={[seedSession()]}
                onOpenSession={vi.fn()}
            />,
        );

        expect(screen.queryByRole('status', {name: 'Refreshing list'})).toBeNull();
    });
});
