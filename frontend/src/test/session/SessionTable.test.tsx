import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {SessionSummary} from '@/lib/api';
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
            loading={false}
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
    it('filter with no matches shows "No sessions found." and not the empty state', async () => {
        renderInRouter(<StatefulSessions sessions={[seedSession()]}/>);

        fireEvent.change(screen.getByLabelText(/filter sessions/i), {
            target: {value: 'does-not-match'},
        });

        await waitFor(() => expect(screen.queryByText('session-one')).toBeNull());
        expect(screen.getByText('No sessions found.')).not.toBeNull();
        expect(screen.queryByText('No sessions yet')).toBeNull();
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
        await waitFor(() => expect(screen.getByText('No sessions found.')).not.toBeNull());

        fireEvent.change(filter, {target: {value: ''}});
        await waitFor(() => {
            expect(screen.getByText('session-one')).not.toBeNull();
            expect(screen.getByText('session-two')).not.toBeNull();
        });
        expect(screen.queryByText('No sessions found.')).toBeNull();
    });

    it('shows the loading state instead of the table while data is pending', () => {
        renderInRouter(
            <SessionTable workspaceId="ws-1" sessions={[]} loading onOpenSession={vi.fn()}/>,
        );

        expect(screen.getByText(/loading sessions/i)).not.toBeNull();
        expect(screen.queryByRole('table', {name: 'Sessions'})).toBeNull();
    });
});
