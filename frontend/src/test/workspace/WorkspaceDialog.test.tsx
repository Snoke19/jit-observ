import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {useState} from 'react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import WorkspaceDialog from '../../features/workspaces/dialog/WorkspaceDialog.tsx';

function ReopenableDialog({
                              onSubmit,
                          }: {
    onSubmit: (id: string | null, values: { name: string; description: string }) => Promise<void>;
}) {
    const [open, setOpen] = useState(true);
    return (
        <>
            <WorkspaceDialog open={open} workspace={null} onOpenChange={setOpen} onSubmit={onSubmit}/>
            <button id="close-workspace-dialog-externally" type="button" onClick={() => setOpen(false)}>
                Close externally
            </button>
            <button type="button" onClick={() => setOpen(true)}>Open dialog</button>
        </>
    );
}

function deferred<T>() {
    let resolve!: (value: T | PromiseLike<T>) => void;
    const promise = new Promise<T>((res) => {
        resolve = res;
    });
    return {promise, resolve};
}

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

afterEach(() => {
    cleanup();
});

describe('field accessibility', () => {
    it('labels the name input and surfaces validation failures as an alert', () => {
        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={vi.fn()}
                onSubmit={vi.fn()}
            />,
        );

        // The accessible name comes from the field label association.
        const nameInput = screen.getByLabelText(/workspace name/i);
        expect(nameInput).not.toBeNull();

        const form = screen.getByRole('button', {name: /create workspace/i}).closest('form');
        expect(form).not.toBeNull();
        fireEvent.submit(form!);

        // Validation failures render as a single role=alert inside the form.
        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: Workspace name is required before continuing.',
        );
    });

    it('labels the description input', () => {
        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={vi.fn()}
                onSubmit={vi.fn()}
            />,
        );

        expect(screen.getByLabelText(/description/i)).not.toBeNull();
    });
});

describe('WorkspaceDialog field state', () => {
    it('reopens with clean fields after a cancel', async () => {
        const onSubmit = vi.fn().mockResolvedValue(undefined);
        render(<ReopenableDialog onSubmit={onSubmit}/>);

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'typed-then-cancelled'},
        });
        fireEvent.click(screen.getByRole('button', {name: /cancel/i}));
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Open dialog'}));
        await screen.findByRole('dialog');

        expect(screen.getByLabelText(/workspace name/i)).toHaveProperty('value', '');
        expect(screen.getByLabelText(/description/i)).toHaveProperty('value', '');
    });

    it('resets fields when the edited workspace changes', () => {
        const onOpenChange = vi.fn();
        const onSubmit = vi.fn();
        const {rerender} = render(
            <WorkspaceDialog
                open
                workspace={seedWorkspace()}
                onOpenChange={onOpenChange}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'unsaved name'},
        });
        fireEvent.change(screen.getByLabelText(/description/i), {
            target: {value: 'unsaved description'},
        });
        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: ''},
        });
        const form = screen.getByRole('button', {name: /save changes/i}).closest('form');
        expect(form).not.toBeNull();
        fireEvent.submit(form!);
        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: Workspace name is required before continuing.',
        );

        rerender(
            <WorkspaceDialog
                open
                workspace={seedWorkspace({id: 'ws-2', name: 'beta', description: 'second workspace'})}
                onOpenChange={onOpenChange}
                onSubmit={onSubmit}
            />,
        );

        expect(screen.getByLabelText(/workspace name/i)).toHaveProperty('value', 'beta');
        expect(screen.getByLabelText(/description/i)).toHaveProperty('value', 'second workspace');
        expect(screen.queryByRole('alert')).toBeNull();
    });
});

describe('WorkspaceDialog submission', () => {
    it('requires a non-blank workspace name', () => {
        const onSubmit = vi.fn();
        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        const form = screen.getByRole('button', {name: /create workspace/i}).closest('form');
        expect(form).not.toBeNull();
        fireEvent.submit(form!);

        expect(screen.getByText('Validation Error: Workspace name is required before continuing.')).not.toBeNull();
        expect(onSubmit).not.toHaveBeenCalled();
    });

    it('enforces the workspace name and description length limits', () => {
        const onSubmit = vi.fn();
        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'n'.repeat(129)},
        });
        fireEvent.submit(screen.getByRole('button', {name: /create workspace/i}).closest('form')!);
        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: Workspace name must be 128 characters or fewer.',
        );
        expect(onSubmit).not.toHaveBeenCalled();

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'valid-name'},
        });
        fireEvent.change(screen.getByLabelText(/description/i), {
            target: {value: 'd'.repeat(1025)},
        });
        fireEvent.submit(screen.getByRole('button', {name: /create workspace/i}).closest('form')!);
        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: Description must be 1024 characters or fewer.',
        );
        expect(onSubmit).not.toHaveBeenCalled();
    });

    it('submits trimmed create values with no workspace id', async () => {
        const onSubmit = vi.fn().mockResolvedValue(undefined);
        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: '  compiler-benchmarks  '},
        });
        fireEvent.change(screen.getByLabelText(/description/i), {
            target: {value: ' optional details '},
        });
        fireEvent.click(screen.getByRole('button', {name: /create workspace/i}));

        await waitFor(() =>
            expect(onSubmit).toHaveBeenCalledWith(null, {
                name: 'compiler-benchmarks',
                description: ' optional details ',
            }),
        );
    });

    it('submits the existing workspace id and trimmed edit values', async () => {
        const onSubmit = vi.fn().mockResolvedValue(undefined);
        render(
            <WorkspaceDialog
                open
                workspace={seedWorkspace()}
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: '  renamed-workspace  '},
        });
        fireEvent.click(screen.getByRole('button', {name: /save changes/i}));

        await waitFor(() =>
            expect(onSubmit).toHaveBeenCalledWith('ws-1', {
                name: 'renamed-workspace',
                description: 'first workspace',
            }),
        );
    });
});

describe('WorkspaceDialog submit guard', () => {
    it('submits only once and blocks Cancel while the save is pending', async () => {
        const save = deferred<void>();
        const onSubmit = vi.fn(() => save.promise);
        const onOpenChange = vi.fn();

        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={onOpenChange}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'compiler-benchmarks'},
        });

        const form = screen.getByRole('button', {name: /create workspace/i}).closest('form');
        expect(form).not.toBeNull();

        // Dispatch synchronously to exercise the race before React can re-render.
        fireEvent.submit(form!);
        fireEvent.submit(form!);

        expect(onSubmit).toHaveBeenCalledTimes(1);
        expect(onOpenChange).not.toHaveBeenCalledWith(false);
        expect(screen.getByLabelText(/workspace name/i)).toHaveProperty('disabled', true);
        expect(screen.getByLabelText(/description/i)).toHaveProperty('disabled', true);

        fireEvent.click(screen.getByRole('button', {name: /cancel/i}));
        expect(onOpenChange).not.toHaveBeenCalledWith(false);

        save.resolve();

        await waitFor(() => {
            expect(onOpenChange).toHaveBeenCalledWith(false);
        });
        expect(onSubmit).toHaveBeenCalledTimes(1);
    });

    it('keeps the dialog open with the failure reason and retries successfully', async () => {
        const onSubmit = vi.fn()
            .mockRejectedValueOnce(new Error('backend unavailable'))
            .mockResolvedValueOnce(undefined);
        const onOpenChange = vi.fn();

        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={onOpenChange}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'compiler-benchmarks'},
        });
        const form = screen.getByRole('button', {name: /create workspace/i}).closest('form');
        expect(form).not.toBeNull();

        fireEvent.submit(form!);

        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to create workspace: backend unavailable',
        );
        expect(screen.getAllByRole('alert')).toHaveLength(1);
        expect(onOpenChange).not.toHaveBeenCalledWith(false);

        const nameInput = screen.getByLabelText(/workspace name/i);
        expect(nameInput).toHaveProperty('value', 'compiler-benchmarks');
        fireEvent.change(nameInput, {target: {value: 'compiler-benchmarks-2'}});
        expect(nameInput).toHaveProperty('value', 'compiler-benchmarks-2');
        expect(screen.queryByRole('alert')).toBeNull();

        await waitFor(() =>
            expect(screen.getByRole('button', {name: /create workspace/i})).toHaveProperty('disabled', false),
        );

        fireEvent.submit(form!);

        await waitFor(() => {
            expect(onOpenChange).toHaveBeenCalledWith(false);
        });
        expect(onSubmit).toHaveBeenCalledTimes(2);
    });

    it('reports update failures in edit mode', async () => {
        const onSubmit = vi.fn().mockRejectedValue(new Error('name conflict'));
        const onOpenChange = vi.fn();

        render(
            <WorkspaceDialog
                open
                workspace={seedWorkspace()}
                onOpenChange={onOpenChange}
                onSubmit={onSubmit}
            />,
        );

        const form = screen.getByRole('button', {name: /save changes/i}).closest('form');
        expect(form).not.toBeNull();

        fireEvent.submit(form!);

        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to update workspace: name conflict',
        );
        expect(screen.getAllByRole('alert')).toHaveLength(1);
        expect(onOpenChange).not.toHaveBeenCalledWith(false);
    });
});


describe('WorkspaceDialog server-side validation errors', () => {
    it('clears a previous failure when the parent closes and reopens the dialog', async () => {
        const onSubmit = vi.fn().mockRejectedValue(new Error('name conflict'));
        render(<ReopenableDialog onSubmit={onSubmit}/>);

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'duplicate-name'},
        });
        fireEvent.click(screen.getByRole('button', {name: /create workspace/i}));

        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to create workspace: name conflict',
        );

        fireEvent.click(document.getElementById('close-workspace-dialog-externally')!);
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Open dialog'}));

        await screen.findByRole('dialog');
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('keeps a name-conflict error visible when only the description changes', async () => {
        const onSubmit = vi.fn().mockRejectedValue(new Error('name conflict'));

        render(
            <WorkspaceDialog
                open
                workspace={null}
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/workspace name/i), {
            target: {value: 'duplicate-name'},
        });

        const form = screen.getByRole('button', {name: /create workspace/i}).closest('form');
        expect(form).not.toBeNull();
        fireEvent.submit(form!);

        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to create workspace: name conflict',
        );

        fireEvent.change(screen.getByLabelText(/description/i), {
            target: {value: 'an unrelated description change'},
        });

        expect(screen.getByRole('alert').textContent).toBe(
            'Failed to create workspace: name conflict',
        );
    });
});
