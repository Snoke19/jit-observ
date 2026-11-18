import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {useState} from 'react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {SessionSummary} from '@/lib/api/types.ts';
import type {CreateSessionValues} from '../../features/sessions/dialog/CreateSessionDialog.tsx';
import CreateSessionDialog from '../../features/sessions/dialog/CreateSessionDialog.tsx';
import DeleteSessionDialog from '../../features/sessions/dialog/DeleteSessionDialog.tsx';

const session: SessionSummary = {
    id: 'sess-1',
    name: 'session-one',
    state: 'DONE',
    status: 'OK',
};

function ReopenableSessionDialog() {
    const [open, setOpen] = useState(true);
    return (
        <>
            <CreateSessionDialog open={open} onOpenChange={setOpen} onSubmit={() => {
            }}/>
            <button id="close-session-dialog-externally" type="button" onClick={() => setOpen(false)}>
                Close externally
            </button>
            <button type="button" onClick={() => setOpen(true)}>Open dialog</button>
        </>
    );
}

function ReopenableSessionDialogWithSubmit({
                                               onSubmit,
                                           }: {
    onSubmit: (values: CreateSessionValues) => void | Promise<void>;
}) {
    const [open, setOpen] = useState(true);
    return (
        <>
            <CreateSessionDialog open={open} onOpenChange={setOpen} onSubmit={onSubmit}/>
            <button id="close-session-dialog-externally" type="button" onClick={() => setOpen(false)}>
                Close externally
            </button>
            <button type="button" onClick={() => setOpen(true)}>Open dialog</button>
        </>
    );
}

afterEach(() => {
    cleanup();
});

describe('session dialogs', () => {
    it('renders the create dialog inside the shared form dialog', () => {
        render(
            <CreateSessionDialog
                open
                onOpenChange={() => {
                }}
                onSubmit={() => {
                }}
            />,
        );

        expect(screen.getByRole('dialog', {name: 'Create New Session'}),).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Close'}),).not.toBeNull();
        expect(document.getElementById('session-create-modal'),).not.toBeNull();
    });

    it('renders the delete dialog inside the shared form dialog', () => {
        render(
            <DeleteSessionDialog
                open
                session={session}
                onOpenChange={() => {
                }}
                onConfirm={async () => 'deleted'}
            />,
        );

        expect(screen.getByRole('dialog', {name: 'Delete Session'}),).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Close'}),).not.toBeNull();
    });

    it('reopens with clean fields after a cancel', async () => {
        render(<ReopenableSessionDialog/>);

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'typed-then-cancelled'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'run.log')]}},
        );
        // The selected file is surfaced via the description's title tooltip.
        expect(screen.getByTitle('run.log')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: /cancel/i}));
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Open dialog'}));
        await screen.findByRole('dialog');

        expect(screen.getByLabelText(/session name/i)).toHaveProperty('value', '');
        expect(screen.queryByTitle('run.log')).toBeNull();
        expect(screen.getByText('Click to select a compilation log file')).not.toBeNull();
        expect((document.querySelector('#session-log-file-input') as HTMLInputElement).value).toBe('');
    });

    it('resets fields and errors when the dialog is closed and reopened', async () => {
        const onSubmit = vi.fn().mockRejectedValue(new Error('upload unavailable'));
        const {rerender} = render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'unsaved-name'},
        });
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'run.log')]}},
        );
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));
        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to create session: upload unavailable',
        );

        // Close and reopen — form fields and errors should reset.
        rerender(
            <CreateSessionDialog
                open={false}
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );
        rerender(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        expect(screen.getByRole('dialog', {name: 'Create New Session'})).not.toBeNull();
        expect(screen.getByLabelText(/session name/i)).toHaveProperty('value', '');
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByText('Click to select a compilation log file')).not.toBeNull();
        expect((document.querySelector('#session-log-file-input') as HTMLInputElement).value).toBe('');
    });

    it('initializes a new session name from the selected file', async () => {
        const onSubmit = vi.fn().mockResolvedValue(undefined);
        const file = new File(['x'], 'run.log');
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [file]}},
        );

        expect(screen.getByLabelText(/session name/i)).toHaveProperty('value', 'run.log');
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        await waitFor(() => expect(onSubmit).toHaveBeenCalledWith({
            name: 'run.log',
            file,
            config: {
                logFormat: 'hotspot',
                projectDirectory: '',
                jdkHome: '/usr/lib/jvm/corretto-17',
            },
        }));
    });

    it('requires a non-empty session name and submits the trimmed value with a file', async () => {
        const onSubmit = vi.fn().mockResolvedValue(undefined);
        const file = new File(['x'], 'run.log');
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: Session name is required before continuing.',
        );
        expect(onSubmit).not.toHaveBeenCalled();

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: '  valid-session  '},
        });
        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: A compilation log is required before continuing.',
        );
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [file]}},
        );
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        expect(screen.queryByRole('alert')).toBeNull();
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        await waitFor(() => expect(onSubmit).toHaveBeenCalledWith({
            name: 'valid-session',
            file,
            config: {
                logFormat: 'hotspot',
                projectDirectory: '',
                jdkHome: '/usr/lib/jvm/corretto-17',
            },
        }));
    });

    it('requires a compilation log before submission', () => {
        const onSubmit = vi.fn();
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'valid-session'},
        });
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: A compilation log is required before continuing.',
        );
        // No file is selected and the submit handler was never invoked.
        expect(
            (document.querySelector('#session-log-file-input') as HTMLInputElement).files?.length ?? 0,
        ).toBe(0);
        expect(onSubmit).not.toHaveBeenCalled();
    });

    it('renders the parsing configuration with the log format select defaulting to HotSpot', () => {
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={vi.fn()}
            />,
        );

        expect(screen.getByLabelText(/project directory/i)).not.toBeNull();
        expect(screen.getByLabelText(/log format/i)).not.toBeNull();
        expect(screen.queryByLabelText(/class locations/i)).toBeNull();
        expect(screen.queryByLabelText(/source locations/i)).toBeNull();
        expect(screen.queryByLabelText(/artifacts directory/i)).toBeNull();
        expect(screen.queryByRole("checkbox", {name: /include jdk sources/i})).toBeNull();
        expect(screen.getByLabelText(/jdk home/i)).not.toBeNull();
        expect(screen.getByLabelText(/log format/i).textContent).toContain('HotSpot LogCompilation');
        // Upload wording is format-neutral; all three formats stay selectable.
        expect(screen.getByText('COMPILATION LOG')).not.toBeNull();
        expect(screen.queryByText(/HOTSPOT COMPILATION LOG/i)).toBeNull();
        expect(screen.queryByText(/hotspot_\*\.log/i)).toBeNull();
        // Options render in the popup only once the select is opened.
        fireEvent.click(screen.getByLabelText(/log format/i));
        expect(screen.getByRole('option', {name: 'HotSpot LogCompilation'})).not.toBeNull();
        expect(screen.getByRole('option', {name: 'OpenJ9'})).not.toBeNull();
        expect(screen.getByRole('option', {name: 'Graal VM'})).not.toBeNull();
    });

    it('submits the parsing configuration entered in the config section', async () => {
        const onSubmit = vi.fn().mockResolvedValue(undefined);
        const file = new File(['x'], 'run.log');
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'session-one'},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [file]}},
        );

        fireEvent.change(screen.getByLabelText(/project directory/i), {
            target: {value: '  /data/project  '},
        });
        fireEvent.change(screen.getByLabelText(/jdk home/i), {
            target: {value: '/usr/jdk'},
        });

        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        await waitFor(() => expect(onSubmit).toHaveBeenCalledWith({
            name: 'session-one',
            file,
            config: {
                logFormat: 'hotspot',
                projectDirectory: '/data/project',
                jdkHome: '/usr/jdk',
            },
        }));
    });

    it('clears the parsing configuration after a reopen', async () => {
        render(<ReopenableSessionDialog/>);

        fireEvent.change(screen.getByLabelText(/project directory/i), {
            target: {value: '/data/project'},
        });
        fireEvent.change(screen.getByLabelText(/jdk home/i), {
            target: {value: '/usr/lib/jvm/corretto-17'},
        });

        fireEvent.click(screen.getByRole('button', {name: /cancel/i}));
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

        fireEvent.click(screen.getByRole('button', {name: 'Open dialog'}));
        await screen.findByRole('dialog');

        expect(screen.getByLabelText(/project directory/i)).toHaveProperty('value', '');
        expect(screen.getByLabelText(/log format/i).textContent).toContain('HotSpot LogCompilation');
        expect(screen.getByLabelText(/jdk home/i)).toHaveProperty('value', '');
    });

    it('limits the automatically initialized filename to 128 characters', () => {
        const file = new File(['x'], `${'a'.repeat(140)}.log`);
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={vi.fn()}
            />,
        );

        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [file]}},
        );

        expect(screen.getByLabelText(/session name/i)).toHaveProperty(
            'value',
            file.name.slice(0, 128),
        );
    });

    it('rejects session names longer than 128 characters', () => {
        const onSubmit = vi.fn();
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 's'.repeat(129)},
        });
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'run.log')]}},
        );
        fireEvent.submit(screen.getByRole('button', {name: 'Create session'}).closest('form')!);

        expect(screen.getByRole('alert').textContent).toBe(
            'Validation Error: Session name must be 128 characters or fewer.',
        );
        expect(onSubmit).not.toHaveBeenCalled();
    });

    it('clears a submission error when the selected file changes', async () => {
        const onSubmit = vi.fn()
            .mockRejectedValueOnce(new Error('upload unavailable'))
            .mockResolvedValueOnce(undefined);
        const file = new File(['x'], 'run.log');
        const previousFile = new File(['y'], 'previous.log');
        render(
            <CreateSessionDialog
                open
                onOpenChange={vi.fn()}
                onSubmit={onSubmit}
            />,
        );

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'session-one'},
        });
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [previousFile]}},
        );
        fireEvent.click(screen.getByRole('button', {name: /create session/i}));
        expect((await screen.findByRole('alert')).textContent).toBe(
            'Failed to create session: upload unavailable',
        );

        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [file]}},
        );

        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByRole('button', {name: 'Create session'})).not.toBeNull();
        fireEvent.click(screen.getByRole('button', {name: 'Create session'}));

        await waitFor(() => expect(onSubmit).toHaveBeenLastCalledWith({
            name: 'session-one',
            file,
            config: {
                logFormat: 'hotspot',
                projectDirectory: '',
                jdkHome: '/usr/lib/jvm/corretto-17',
            },
        }));
    });

    it('clears a submission error when the parent closes and reopens the dialog', async () => {
        const onSubmit = vi.fn().mockRejectedValueOnce(new Error('upload unavailable'));
        render(<ReopenableSessionDialogWithSubmit onSubmit={onSubmit}/>);

        fireEvent.change(screen.getByLabelText(/session name/i), {
            target: {value: 'session-one'},
        });
        fireEvent.change(
            document.querySelector('#session-jdk-home-input') as HTMLInputElement,
            {target: {value: '/usr/lib/jvm/corretto-17'}},
        );
        fireEvent.change(
            document.querySelector('#session-log-file-input') as HTMLInputElement,
            {target: {files: [new File(['x'], 'run.log')]}},
        );
        fireEvent.click(screen.getByRole('button', {name: /create session/i}));
        expect((await screen.findByRole('alert')).textContent).toBe('Failed to create session: upload unavailable');

        fireEvent.click(document.getElementById('close-session-dialog-externally')!);
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        fireEvent.click(screen.getByRole('button', {name: 'Open dialog'}));

        await screen.findByRole('dialog');
        expect(screen.queryByRole('alert')).toBeNull();
    });
});
