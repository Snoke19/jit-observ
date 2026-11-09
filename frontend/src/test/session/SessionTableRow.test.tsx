import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import type {SessionSummary} from '@/lib/api';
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

function renderRow(session?: Partial<SessionSummary>, disabled = false) {
    const onOpen = vi.fn();
    const onDelete = vi.fn();
    render(
        <table>
            <tbody>
            <SessionTableRow
                session={seed(session)}
                disabled={disabled}
                onOpen={onOpen}
                onDelete={onDelete}
            />
            </tbody>
        </table>,
    );
    return {onOpen, onDelete};
}

afterEach(() => {
    cleanup();
});

describe('SessionTableRow actions', () => {
    it('renders only Open and Delete buttons with accessible names', () => {
        renderRow();

        expect(screen.getByRole('button', {name: 'Open session session-one'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Delete session session-one'})).not.toBeNull();
        // No Upload/re-upload action — each session accepts exactly one log.
        expect(screen.queryByRole('button', {name: /upload/i})).toBeNull();
    });

    it('disables action buttons when disabled=true', () => {
        renderRow({}, true);

        expect(screen.getByRole('button', {name: 'Open session session-one'})).toHaveProperty('disabled', true);
        expect(screen.getByRole('button', {name: 'Delete session session-one'})).toHaveProperty('disabled', true);
    });

    it('Delete button stopPropagation prevents row onClick (onOpen) from firing', () => {
        const {onOpen, onDelete} = renderRow();

        fireEvent.click(screen.getByRole('button', {name: 'Delete session session-one'}));
        expect(onDelete).toHaveBeenCalledTimes(1);
        expect(onDelete).toHaveBeenCalledWith(expect.objectContaining({id: 'sess-1', name: 'session-one'}));
        expect(onOpen).not.toHaveBeenCalled();
    });

    it('clicking the row body invokes onOpen to open the session', () => {
        const {onOpen, onDelete} = renderRow();

        fireEvent.click(screen.getByText('session-one'));
        expect(onOpen).toHaveBeenCalled();
        expect(onDelete).not.toHaveBeenCalled();
    });

    it('uses the session name in accessible labels for other sessions too', () => {
        renderRow({id: 'sess-p', name: 'pending-one', state: 'PENDING', status: null});

        expect(screen.getByRole('button', {name: 'Open session pending-one'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Delete session pending-one'})).not.toBeNull();
        expect(screen.queryByRole('button', {name: /upload/i})).toBeNull();
    });

    it('falls back to the session id as the display name for legacy null-name rows', () => {
        renderRow({name: null});

        expect(screen.getByText('sess-1')).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Open session sess-1'})).not.toBeNull();
        expect(screen.getByRole('button', {name: 'Delete session sess-1'})).not.toBeNull();
    });
});

describe('SessionTableRow diagnostics — derived from state/status only', () => {
    it('FAILED renders the failure message', () => {
        renderRow({state: 'FAILED', status: null});
        expect(screen.getByText('Session processing failed.')).not.toBeNull();
    });

    it('PENDING renders the awaiting-upload message', () => {
        renderRow({state: 'PENDING', status: null});
        expect(screen.getByText('Awaiting HotSpot compilation log upload...')).not.toBeNull();
    });

    it('RUNNING renders the parsing message', () => {
        renderRow({state: 'RUNNING', status: null});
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
