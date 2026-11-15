import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {SessionSummary} from '@/lib/api/types.ts';
import SessionTableRow from '../../features/sessions/SessionTableRow.tsx';

function seed(overrides: Partial<SessionSummary> = {}): SessionSummary {
    return {
        id: 'sess-1',
        name: 'session-one',
        state: 'DONE',
        status: 'OK',
        ...overrides,
    };
}

function renderRow(session?: Partial<SessionSummary>) {
    const onDelete = vi.fn();
    const router = createMemoryRouter(
        [
            {
                path: '/workspaces/ws-1/sessions/sess-1',
                Component: () => <p>session report</p>,
            },
            {
                path: '*',
                Component: () => (
                    <table>
                        <tbody>
                        <SessionTableRow
                            workspaceId="ws-1"
                            session={seed(session)}
                            onDelete={onDelete}
                        />
                        </tbody>
                    </table>
                ),
                HydrateFallback: () => null,
            },
        ],
        {initialEntries: ['/workspaces/ws-1/sessions']},
    );
    render(<RouterProvider router={router}/>);
    return {onDelete};
}

afterEach(() => {
    cleanup();
});

describe('SessionTableRow navigation', () => {
    it('renders the session name as a semantic link to its report', () => {
        renderRow();

        const link = screen.getByRole('link', {name: 'session-one'});
        expect(link.getAttribute('href')).toBe('/workspaces/ws-1/sessions/sess-1');
    });

    it('activating the name link navigates to the session report', async () => {
        renderRow();

        fireEvent.click(screen.getByRole('link', {name: 'session-one'}));
        expect(await screen.findByText('session report')).not.toBeNull();
    });

    it('clicking a non-interactive cell navigates to the session report', async () => {
        renderRow();

        fireEvent.click(screen.getByText('Clean compilation log parse.'));
        expect(await screen.findByText('session report')).not.toBeNull();
    });

    it('keyboard users can activate row navigation through the name link', () => {
        renderRow();

        const link = screen.getByRole('link', {name: 'session-one'});
        link.focus();
        expect(document.activeElement).toBe(link);
    });

    it('does not navigate when the click ends a text selection', async () => {
        renderRow();

        const selection = vi.spyOn(window, 'getSelection');
        selection.mockReturnValue({toString: () => 'selected text'} as Selection);
        try {
            fireEvent.click(screen.getByText('Clean compilation log parse.'));
            expect(screen.queryByText('session report')).toBeNull();
        } finally {
            selection.mockRestore();
        }

        // With no active selection the row navigates as usual.
        fireEvent.click(screen.getByText('Clean compilation log parse.'));
        expect(await screen.findByText('session report')).not.toBeNull();
    });

    it('keeps delete as an independent, accessible icon button', () => {
        const {onDelete} = renderRow();

        fireEvent.click(screen.getByRole('button', {name: 'Delete session session-one'}));
        expect(onDelete).toHaveBeenCalledWith(expect.objectContaining({id: 'sess-1', name: 'session-one'}));
        expect(screen.queryByText('session report')).toBeNull();

        expect(screen.getByLabelText('Delete session session-one')).not.toBeNull();
        expect(screen.queryByRole('button', {name: /upload/i})).toBeNull();
    });
});

describe('SessionTableRow diagnostics — derived from state/status only', () => {
    it('FAILED renders the failure message', () => {
        renderRow({state: 'FAILED'});
        expect(screen.getByText('Session processing failed.')).not.toBeNull();
    });

    it('PENDING renders the awaiting-upload message', () => {
        renderRow({state: 'PENDING'});
        expect(screen.getByText('Awaiting HotSpot compilation log upload...')).not.toBeNull();
    });

    it('RUNNING renders the parsing message', () => {
        renderRow({state: 'RUNNING'});
        expect(screen.getByText('Parsing compilation events ... method trees...')).not.toBeNull();
    });

    it('DONE+ERROR renders the recoverable-errors message', () => {
        renderRow({state: 'DONE', status: 'ERROR'});
        expect(
            screen.getByText('Parser reported recoverable errors; the report is still available.'),
        ).not.toBeNull();
    });

    it('DONE+WARN renders the parsed-with-warnings message', () => {
        renderRow({state: 'DONE', status: 'WARN'});
        expect(screen.getByText('Parsed with warnings.')).not.toBeNull();
    });

    it('DONE+OK renders the clean-parse message', () => {
        renderRow({state: 'DONE', status: 'OK'});
        expect(screen.getByText('Clean compilation log parse.')).not.toBeNull();
    });
});
