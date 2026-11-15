import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import DeleteWorkspaceDialog from '../../features/workspaces/dialog/DeleteWorkspaceDialog.tsx';
import type {DeleteResult} from '@/components/common/dialog/DeleteDialog.tsx';

function seedWorkspace(overrides: Partial<WorkspaceSummary> = {}): WorkspaceSummary {
    return {
        id: 'ws-1',
        name: 'alpha',
        description: 'first workspace',
        createdAt: '2026-10-06T10:00:00Z',
        sessionCount: 2,
        ...overrides,
    };
}

function renderDialog(overrides: {
    open?: boolean;
    workspace?: WorkspaceSummary | null;
    onOpenChange?: (open: boolean) => void;
    onConfirm?: (workspace: WorkspaceSummary) => Promise<DeleteResult>;
} = {}) {
    const onOpenChange = vi.fn(overrides.onOpenChange);
    const onConfirm = vi.fn(
        overrides.onConfirm ?? (() => Promise.resolve('deleted' as const)),
    );
    const baseProps = {
        open: overrides.open ?? true,
        workspace: overrides.workspace === undefined ? seedWorkspace() : overrides.workspace,
        onOpenChange,
        onConfirm,
    };
    const view = render(<DeleteWorkspaceDialog {...baseProps} />);
    return {
        ...view,
        onOpenChange,
        onConfirm,
        rerenderDialog: (next: Partial<typeof baseProps>) => view.rerender(
            <DeleteWorkspaceDialog {...baseProps} {...next} />
        )
    };
}

afterEach(() => {
    cleanup();
});

describe('rendering', () => {
    it('renders an accessible dialog when open', () => {
        renderDialog();

        expect(screen.getByRole('dialog', {name: 'Delete Workspace'}),).not.toBeNull();
    });

    it('shows the workspace name in the confirmation message', () => {
        renderDialog({workspace: seedWorkspace({name: 'alpha'})});

        expect(screen.getByText(/'alpha'/)).not.toBeNull();
        expect(screen.getByRole('dialog', {name: 'Delete Workspace'}).textContent).toContain(
            "Are you sure you want to delete workspace 'alpha'? This action cannot be undone.",
        );
    });

    it('lists the hooks that will be permanently removed', () => {
        renderDialog();

        expect(screen.getByText('Workspace Details'),).not.toBeNull();
        expect(screen.getByText('All Diagnostic Sessions')).not.toBeNull();
        expect(screen.getByText('Persisted Analysis Reports')).not.toBeNull();
    });

    it('does not claim unverified hooks is removed', () => {
        renderDialog();

        expect(
            screen.queryByText(
                /tiered events|benchmark runs|inlining graphs|escape analysis|deoptimization heatmaps/i,
            ),
        ).toBeNull();
    });
});

describe('dismissal', () => {
    it('closes through Cancel without calling onConfirm', () => {
        const {onOpenChange, onConfirm} = renderDialog();

        fireEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(onOpenChange).toHaveBeenCalled();
        expect(onOpenChange.mock.calls[0][0]).toBe(false);
        expect(onConfirm).not.toHaveBeenCalled();
    });

    it('closes through Escape without calling onConfirm', () => {
        const {onOpenChange, onConfirm} = renderDialog();

        fireEvent.keyDown(document, {key: 'Escape', code: 'Escape'});

        expect(onOpenChange).toHaveBeenCalled();
        expect(onOpenChange.mock.calls[0][0]).toBe(false);
        expect(onConfirm).not.toHaveBeenCalled();
    });
});

describe('confirmation', () => {
    it('calls onConfirm once with the selected workspace and closes the dialog', async () => {
        const workspace = seedWorkspace();
        const {onOpenChange, onConfirm} = renderDialog({workspace});

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));

        expect(onConfirm).toHaveBeenCalledTimes(1);
        expect(onConfirm).toHaveBeenCalledWith(workspace);
        await waitFor(() =>
            expect(onOpenChange).toHaveBeenCalledWith(false),
        );
    });

    it('closes only after an async deletion resolves', async () => {
        let resolveDelete!: (value: DeleteResult) => void;
        const onOpenChange = vi.fn();
        const {onConfirm} = renderDialog({onOpenChange});
        onConfirm.mockImplementation(
            () => new Promise<DeleteResult>((resolve) => {
                resolveDelete = resolve;
            }),
        );

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));

        await screen.findByText(/deleting workspace/i);
        expect(onOpenChange).not.toHaveBeenCalledWith(false);

        resolveDelete('deleted');

        await waitFor(() =>
            expect(onOpenChange).toHaveBeenCalledWith(false),
        );
    });

    it('stays open and allows retry when deletion rejects', async () => {
        const onOpenChange = vi.fn();
        const {onConfirm} = renderDialog({onOpenChange});
        onConfirm
            .mockRejectedValueOnce(new Error('storage unavailable'))
            .mockResolvedValueOnce("deleted");

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));

        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to delete workspace: storage unavailable',
        );
        expect(onConfirm).toHaveBeenCalledTimes(1);
        expect(onOpenChange).not.toHaveBeenCalledWith(false);
        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'Delete Workspace'})).toHaveProperty('disabled', false),
        );

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));

        await waitFor(() =>
            expect(onOpenChange).toHaveBeenCalledWith(false),
        );
        expect(onConfirm).toHaveBeenCalledTimes(2);
    });

    it('stays open and does not report success when onConfirm resolves to already-in-progress', async () => {
        const onOpenChange = vi.fn();
        const {onConfirm} = renderDialog({onOpenChange});
        onConfirm.mockResolvedValue('already-in-progress');

        fireEvent.click(screen.getByRole('button', {name: 'Delete Workspace'}));

        await waitFor(() => expect(onConfirm).toHaveBeenCalledTimes(1));
        expect(onOpenChange).not.toHaveBeenCalledWith(false);
        expect((await screen.findByRole('alert')).textContent).toBe(
            'A delete for this item is already in progress.',
        );
        expect(screen.queryByText(/deleted successfully/i)).toBeNull();
        expect(screen.getByRole('button', {name: 'Delete Workspace'})).toHaveProperty('disabled', false);
    });

    it('blocks duplicate confirmations and dismissal while deletion is pending', async () => {
        let resolveDelete!: (value: DeleteResult) => void;
        const {onOpenChange, onConfirm} = renderDialog();
        onConfirm.mockReturnValue(
            new Promise<DeleteResult>((resolve) => {
                resolveDelete = resolve;
            }),
        );

        const confirm = screen.getByRole('button', {name: 'Delete Workspace'});
        fireEvent.click(confirm);
        fireEvent.click(confirm);

        expect(onConfirm).toHaveBeenCalledTimes(1);
        await screen.findByText(/deleting workspace/i);

        fireEvent.click(screen.getByRole('button', {name: 'Cancel'}));
        fireEvent.keyDown(document, {key: 'Escape', code: 'Escape'});
        expect(onOpenChange).not.toHaveBeenCalledWith(false);

        resolveDelete("deleted");

        await waitFor(() =>
            expect(onOpenChange).toHaveBeenCalledWith(false),
        );
    });

    it('disables confirmation when there is no workspace', () => {
        const {onConfirm} = renderDialog({workspace: null});

        const confirm = screen.getByRole('button', {name: 'Delete Workspace'});
        expect(confirm).toHaveProperty('disabled', true);

        fireEvent.click(confirm);
        expect(onConfirm).not.toHaveBeenCalled();
    });
});

describe('prop changes', () => {
    it('reflects a changed workspace while open', () => {
        const {rerenderDialog} = renderDialog();

        expect(screen.getByText(/'alpha'/)).not.toBeNull();

        rerenderDialog({workspace: seedWorkspace({id: 'ws-2', name: 'beta'}),});

        expect(screen.getByText(/'beta'/)).not.toBeNull();
        expect(screen.queryByText(/'alpha'/)).toBeNull();
    });

    it('hides the dialog when open becomes false and shows it again when true', () => {
        const {rerenderDialog} = renderDialog();

        rerenderDialog({open: false});
        expect(screen.queryByRole('dialog', {name: 'Delete Workspace'}),).toBeNull();

        rerenderDialog({open: true});
        expect(screen.getByRole('dialog', {name: 'Delete Workspace'}),).not.toBeNull();
    });
});
