import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import {WorkspaceRow} from '@/features/workspaces/WorkspaceRow.tsx';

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
                        <WorkspaceRow workspace={workspace} onEdit={onEdit} onDelete={onDelete}/>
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
    it('navigates through a semantic link on the workspace name', () => {
        renderRow();

        const link = screen.getByRole('link', {name: 'alpha'});
        expect(link.getAttribute('href')).toBe('/workspaces/ws-1/sessions');
    });

    it('opens the workspace when any part of the row is clicked', async () => {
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

        // With no active selection the row navigates as usual.
        fireEvent.click(screen.getByText('first workspace'));
        expect(await screen.findByText('workspace sessions')).not.toBeNull();
    });

    it('does not navigate when an action button or the link is used', async () => {
        const {onEdit, onDelete} = renderRow();

        fireEvent.click(screen.getByRole('button', {name: 'Edit Workspace'}));
        expect(onEdit).toHaveBeenCalledTimes(1);
        expect(screen.queryByText('workspace sessions')).toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));
        expect(onDelete).toHaveBeenCalledTimes(1);
        expect(screen.queryByText('workspace sessions')).toBeNull();

        fireEvent.click(screen.getByRole('link', {name: 'alpha'}));
        expect(await screen.findByText('workspace sessions')).not.toBeNull();
        expect(onEdit).toHaveBeenCalledTimes(1);
        expect(onDelete).toHaveBeenCalledTimes(1);
    });

    it('keeps edit and delete as independent, accessible icon buttons', () => {
        const {onEdit, onDelete} = renderRow();

        fireEvent.click(screen.getByRole('button', {name: 'Edit Workspace'}));
        expect(onEdit).toHaveBeenCalledWith(workspace);

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));
        expect(onDelete).toHaveBeenCalledWith(workspace);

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
