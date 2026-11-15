import {type ReactElement} from 'react';
import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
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

type WorkspaceListProps = React.ComponentProps<typeof WorkspaceTable>;

// The table renders inside a data router because its mutation hooks use the
// router's revalidator. Loading/error transitions against the real loaders
// are covered end-to-end in src/test/routing.test.tsx.
function renderInRouter(ui: ReactElement) {
    const router = createMemoryRouter(
        [{path: '*', Component: () => ui}],
        {initialEntries: ['/x']},
    );
    return render(<RouterProvider router={router}/>);
}

function renderList(props: Partial<WorkspaceListProps> = {}) {
    return renderInRouter(
        <WorkspaceTable
            workspaces={[]}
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
    });

    it('keeps the rows visible and marks the refresh during background revalidation', () => {
        renderList({workspaces: [seedSummary()], refreshing: true});

        // Background revalidation preserves the rendered data and only adds
        // the subtle refresh indicator next to the result count.
        expect(screen.getByText('alpha')).not.toBeNull();
        expect(screen.getByRole('table')).not.toBeNull();
        expect(screen.getByRole('status', {name: 'Refreshing list'})).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
    });

    it('shows no refresh indicator while the list is idle', () => {
        renderList({workspaces: [seedSummary()]});

        expect(screen.queryByRole('status', {name: 'Refreshing list'})).toBeNull();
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

    it('successful response with no records shows the empty state, not loading or error', () => {
        renderList();

        expect(screen.getByText('No workspaces yet')).not.toBeNull();
        expect(screen.queryByText(/loading workspaces/i)).toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.queryByRole('table')).toBeNull();
    });

    it('filter with no matches shows no-results with a Clear filter action', async () => {
        renderList({workspaces: [seedSummary()]});

        await screen.findByText('alpha');

        fireEvent.change(screen.getByRole('textbox', {name: 'Filter workspaces'}), {
            target: {value: 'does-not-exist'},
        });

        await waitFor(() => expect(screen.queryByText('alpha')).toBeNull());
        expect(screen.getByText(/no workspaces match your filter/i)).not.toBeNull();
        expect(screen.queryByText('No workspaces yet')).toBeNull();
        expect(screen.getByRole('button', {name: /clear filter/i})).not.toBeNull();
    });

    it('clearing the filter from no-results restores the rows', async () => {
        renderList({workspaces: [seedSummary(), seedSummary({id: 'ws-2', name: 'beta'})]});

        await screen.findByText('alpha');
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
