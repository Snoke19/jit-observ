import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import {WorkspaceTableRow} from '@/features/workspaces/WorkspaceTableRow.tsx';

const workspace: WorkspaceSummary = {
    id: 'ws-1',
    name: 'alpha',
    description: 'first workspace',
    createdAt: '2026-10-06T10:00:00Z',
    sessionCount: 2,
};

function renderRow() {
    const onEdit = vi.fn();
    const onDelete = vi.fn();
    const router = createMemoryRouter(
        [
            {
                path: '/workspaces/ws-1/sessions',
                Component: () => <p>workspace sessions</p>,
            },
            {
                path: '*',
                Component: () => (
                    <table>
                        <tbody>
                        <WorkspaceTableRow workspace={workspace} onEdit={onEdit} onDelete={onDelete}/>
                        </tbody>
                    </table>
                ),
                HydrateFallback: () => null,
            },
        ],
        {initialEntries: ['/workspaces']},
    );
    render(<RouterProvider router={router}/>);
    return {onEdit, onDelete};
}

afterEach(() => {
    cleanup();
});

describe('workspace row', () => {
    it('renders the workspace name as plain text, not a link', () => {
        renderRow();

        expect(screen.getByText('alpha')).not.toBeNull();
        expect(screen.queryByRole('link', {name: 'alpha'})).toBeNull();
    });

    it('activating the name cell navigates to the workspace session list', async () => {
        renderRow();

        fireEvent.click(screen.getByText('alpha'));
        expect(await screen.findByText('workspace sessions')).not.toBeNull();
    });

    it('clicking a non-interactive cell navigates to the workspace session list', async () => {
        renderRow();

        fireEvent.click(screen.getByText('first workspace'));
        expect(await screen.findByText('workspace sessions')).not.toBeNull();
    });

    it('does not navigate when the click ends a text selection', async () => {
        renderRow();

        const selection = vi.spyOn(window, 'getSelection');
        selection.mockReturnValue({toString: () => 'selected text'} as Selection);
        try {
            fireEvent.click(screen.getByText('first workspace'));
            expect(screen.queryByText('workspace sessions')).toBeNull();
        } finally {
            selection.mockRestore();
        }

        fireEvent.click(screen.getByText('first workspace'));
        expect(await screen.findByText('workspace sessions')).not.toBeNull();
    });

    it('keeps edit and delete as independent, accessible icon buttons', () => {
        const {onEdit, onDelete} = renderRow();

        fireEvent.click(screen.getByRole('button', {name: 'Edit Workspace'}));
        expect(onEdit).toHaveBeenCalledWith(workspace);
        expect(screen.queryByText('workspace sessions')).toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));
        expect(onDelete).toHaveBeenCalledWith(workspace);
        expect(screen.queryByText('workspace sessions')).toBeNull();

        expect(screen.getByLabelText('Edit Workspace')).not.toBeNull();
        expect(screen.getByLabelText('Delete Workspace')).not.toBeNull();
    });

    it('renders the metadata cells it is given', () => {
        renderRow();

        expect(screen.getByText('first workspace')).not.toBeNull();
        expect(screen.getByText('2')).not.toBeNull();
        expect(screen.getByText(/2026-10-06/)).not.toBeNull();
    });
});
