import {type ComponentProps, useState} from 'react';
import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api';
import WorkspaceTable from '../../features/workspaces/WorkspaceTable.tsx';

function seedSummary(overrides: Partial<WorkspaceSummary> = {}): WorkspaceSummary {
    return {
        id: 'ws-1',
        name: 'alpha',
        description: 'first workspace',
        createdAt: '2026-10-06T10:00:00Z',
        sessionCount: 2,
        ...overrides,
    };
}

type WorkspaceListProps = ComponentProps<typeof WorkspaceTable>;

function renderList(props: Partial<WorkspaceListProps> = {}) {
    return render(
        <WorkspaceTable
            workspaces={[]}
            onWorkspacesChange={vi.fn()}
            loading={false}
            loadError={null}
            onRetry={vi.fn()}
            onOpenWorkspace={vi.fn()}
            {...props}
        />,
    );
}

afterEach(() => {
    cleanup();
});

describe('controlled rendering', () => {
    it('renders the workspaces it is given', () => {
        renderList({
            workspaces: [
                seedSummary(),
                seedSummary({id: 'ws-2', name: 'beta'}),
            ],
        });

        expect(screen.getByText('alpha')).not.toBeNull();
        expect(screen.getByText('beta')).not.toBeNull();
    });

    it('labels the workspace filter input', () => {
        renderList();

        expect(
            screen.getByRole('textbox', {name: 'Filter workspaces'}),
        ).not.toBeNull();
    });

    it('filters rows by query', async () => {
        renderList({
            workspaces: [
                seedSummary(),
                seedSummary({id: 'ws-2', name: 'beta'}),
            ],
        });

        fireEvent.change(screen.getByRole('textbox', {name: 'Filter workspaces'}), {
            target: {value: 'beta'},
        });

        await waitFor(() => expect(screen.queryByText('alpha')).toBeNull());
        expect(screen.getByText('beta')).not.toBeNull();
    });

    it('shows the empty-list message when there are no workspaces', () => {
        renderList();

        expect(
            screen.getByText('No workspaces yet'),
        ).not.toBeNull();
        expect(screen.queryByText('No workspaces found.')).toBeNull();
    });

    it('shows the loading state instead of an empty message while loading', () => {
        renderList({loading: true});

        expect(screen.getByText(/loading workspaces/i)).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
    });

    it('hides cached rows and counts while loading', () => {
        renderList({loading: true, workspaces: [seedSummary()]});

        expect(screen.getByText(/Loading workspaces.../i)).not.toBeNull();
        expect(screen.queryByText('alpha')).toBeNull();
        expect(screen.queryByRole('table')).toBeNull();
        expect(screen.getByText('0 results')).not.toBeNull();
    });

    it('hides cached rows after a failed workspace refresh', () => {
        renderList({
            workspaces: [seedSummary()],
            loadError: 'Failed to load workspaces: Network request failed: connection refused',
        });

        expect(screen.getByRole('alert')).not.toBeNull();
        expect(screen.queryByRole('table')).toBeNull();
        expect(screen.queryByText('alpha')).toBeNull();
    });

    it('shows the error panel and calls onRetry when there are no rows', () => {
        const onRetry = vi.fn();
        renderList({
            loadError: 'Failed to load workspaces: Network request failed: connection refused',
            onRetry,
        });

        expect(
            screen.getByText(/failed to load workspaces/i),
        ).not.toBeNull();
        fireEvent.click(screen.getByRole('button', {name: /retry/i}));
        expect(onRetry).toHaveBeenCalledTimes(1);
    });
});

describe('status transitions', () => {
    function StatefulList({initialWorkspaces = []}: { initialWorkspaces?: WorkspaceSummary[] }) {
        const [workspaces, setWorkspaces] = useState<WorkspaceSummary[]>(initialWorkspaces);
        const [loading, setLoading] = useState(false);
        const [loadError, setLoadError] = useState<string | null>(null);
        return (
            <WorkspaceTable
                workspaces={workspaces}
                onWorkspacesChange={setWorkspaces}
                loading={loading}
                loadError={loadError}
                onRetry={() => {
                    setLoadError(null);
                    setLoading(true);
                }}
                onOpenWorkspace={vi.fn()}
            />
        );
    }

    it('initial loading state shows spinner and hides empty content', () => {
        render(
            <WorkspaceTable
                workspaces={[]}
                onWorkspacesChange={vi.fn()}
                loading={true}
                loadError={null}
                onRetry={vi.fn()}
                onOpenWorkspace={vi.fn()}
            />,
        );
        expect(screen.getByText(/loading workspaces/i)).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
        expect(screen.queryByRole('table')).toBeNull();
    });

    it('initial loading -> error shows the alert with Retry, not empty content', () => {
        const onRetry = vi.fn();
        const {rerender} = render(
            <WorkspaceTable
                workspaces={[]}
                onWorkspacesChange={vi.fn()}
                loading={true}
                loadError={null}
                onRetry={onRetry}
                onOpenWorkspace={vi.fn()}
            />,
        );
        expect(screen.getByText(/loading workspaces/i)).not.toBeNull();

        rerender(
            <WorkspaceTable
                workspaces={[]}
                onWorkspacesChange={vi.fn()}
                loading={false}
                loadError="Failed to load workspaces: server unreachable (HTTP 500)"
                onRetry={onRetry}
                onOpenWorkspace={vi.fn()}
            />,
        );

        expect(screen.queryByText(/loading workspaces/i)).toBeNull();
        expect(screen.getByRole('alert')).not.toBeNull();
        expect(screen.getByText(/server unreachable \(HTTP 500\)/)).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
        expect(screen.queryByRole('table')).toBeNull();

        fireEvent.click(screen.getByRole('button', {name: /retry/i}));
        expect(onRetry).toHaveBeenCalledTimes(1);
    });

    it('error -> retry -> successful data renders rows and clears error', () => {
        const onRetry = vi.fn();
        const {rerender} = render(
            <WorkspaceTable
                workspaces={[]}
                onWorkspacesChange={vi.fn()}
                loading={false}
                loadError="Failed to load workspaces: boom"
                onRetry={onRetry}
                onOpenWorkspace={vi.fn()}
            />,
        );
        expect(screen.getByRole('alert')).not.toBeNull();

        // Retry triggers loading.
        fireEvent.click(screen.getByRole('button', {name: /retry/i}));
        expect(onRetry).toHaveBeenCalledTimes(1);
        rerender(
            <WorkspaceTable
                workspaces={[]}
                onWorkspacesChange={vi.fn()}
                loading={true}
                loadError={null}
                onRetry={onRetry}
                onOpenWorkspace={vi.fn()}
            />,
        );
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByText(/loading workspaces/i)).not.toBeNull();

        // Request resolves with data.
        rerender(
            <WorkspaceTable
                workspaces={[seedSummary()]}
                onWorkspacesChange={vi.fn()}
                loading={false}
                loadError={null}
                onRetry={onRetry}
                onOpenWorkspace={vi.fn()}
            />,
        );
        expect(screen.queryByText(/loading workspaces/i)).toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByRole('table')).not.toBeNull();
        expect(screen.getByText('alpha')).not.toBeNull();
    });

    it('existing data -> refresh failure keeps the error panel and hides cached rows (current design)', () => {
        const {rerender} = render(
            <WorkspaceTable
                workspaces={[seedSummary()]}
                onWorkspacesChange={vi.fn()}
                loading={false}
                loadError={null}
                onRetry={vi.fn()}
                onOpenWorkspace={vi.fn()}
            />,
        );
        expect(screen.getByRole('table')).not.toBeNull();

        rerender(
            <WorkspaceTable
                workspaces={[seedSummary()]}
                onWorkspacesChange={vi.fn()}
                loading={false}
                loadError="Failed to load workspaces: store unavailable (HTTP 500)"
                onRetry={vi.fn()}
                onOpenWorkspace={vi.fn()}
            />,
        );
        // Current design: loadError hides cached rows and shows the error panel.
        expect(screen.getByRole('alert')).not.toBeNull();
        expect(screen.queryByRole('table')).toBeNull();
        expect(screen.queryByText('alpha')).toBeNull();
    });

    it('successful response with no records shows the empty state, not loading or error', () => {
        render(<StatefulList initialWorkspaces={[]}/>);
        expect(screen.getByText('No workspaces yet')).not.toBeNull();
        expect(screen.queryByText(/loading workspaces/i)).toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.queryByRole('table')).toBeNull();
    });

    it('filter with no matches shows no-results with a Clear filter action', async () => {
        render(<StatefulList initialWorkspaces={[seedSummary()]}/>);

        expect(await screen.findByText('alpha')).not.toBeNull();

        fireEvent.change(screen.getByRole('textbox', {name: 'Filter workspaces'}), {
            target: {value: 'does-not-exist'},
        });

        await waitFor(() => expect(screen.queryByText('alpha')).toBeNull());
        expect(screen.getByText(/no workspaces match your filter/i)).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
        expect(screen.getByRole('button', {name: /clear filter/i})).not.toBeNull();
    });

    it('clearing the filter from no-results restores the rows', async () => {
        render(<StatefulList initialWorkspaces={[seedSummary(), seedSummary({id: 'ws-2', name: 'beta'})]}/>);

        expect(await screen.findByText('alpha')).not.toBeNull();
        expect(screen.getByText('beta')).not.toBeNull();

        fireEvent.change(screen.getByRole('textbox', {name: 'Filter workspaces'}), {
            target: {value: 'beta'},
        });
        await waitFor(() => expect(screen.queryByText('alpha')).toBeNull());
        expect(screen.getByText('beta')).not.toBeNull();

        fireEvent.change(screen.getByRole('textbox', {name: 'Filter workspaces'}), {
            target: {value: 'nope'},
        });
        await waitFor(() =>
            expect(screen.getByText(/no workspaces match your filter/i)).not.toBeNull(),
        );

        fireEvent.click(screen.getByRole('button', {name: /clear filter/i}));
        await waitFor(() => {
            expect(screen.getByText('alpha')).not.toBeNull();
            expect(screen.getByText('beta')).not.toBeNull();
        });
        expect(screen.queryByText(/no workspaces match your filter/i)).toBeNull();
    });
});
