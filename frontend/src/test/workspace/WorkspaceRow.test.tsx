import {cleanup, fireEvent, render, screen} from '@testing-library/react';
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
    const onOpen = vi.fn();
    const onEdit = vi.fn();
    const onDelete = vi.fn();
    render(
        <table>
            <tbody>
            <WorkspaceRow
                workspace={workspace}
                onOpen={onOpen}
                onEdit={onEdit}
                onDelete={onDelete}
            />
            </tbody>
        </table>,
    );
    return {onOpen, onEdit, onDelete};
}

afterEach(() => {
    cleanup();
});

describe('workspace row actions', () => {
    it('opens through the row and the dedicated Open button', () => {
        const {onOpen} = renderRow();

        fireEvent.click(screen.getByText('alpha'));
        expect(onOpen).toHaveBeenCalledTimes(1);

        fireEvent.click(screen.getByRole('button', {name: 'Open Workspace'}));
        expect(onOpen).toHaveBeenCalledTimes(2);
        expect(onOpen).toHaveBeenCalledWith(workspace);
    });

    it('keeps edit and delete independent from opening', () => {
        const {onOpen, onEdit, onDelete} = renderRow();

        fireEvent.click(screen.getByRole('button', {name: 'Edit Workspace'}));
        expect(onEdit).toHaveBeenCalledWith(workspace);
        expect(onOpen).not.toHaveBeenCalled();

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));
        expect(onDelete).toHaveBeenCalledWith(workspace);
        expect(onOpen).not.toHaveBeenCalled();
    });
});
