import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import ListStatus from '@/components/common/status-panel/ListStatus.tsx';

afterEach(cleanup);

describe('ListStatus error state', () => {
    it('renders the Retry control only when a retry action is provided', () => {
        render(<ListStatus status={{state: 'error', message: 'boom', onRetry: () => undefined}}/>);

        expect(screen.getByRole('button', {name: 'Retry'})).not.toBeNull();
    });

    it('renders no Retry control when the error does not support retry', () => {
        render(<ListStatus status={{state: 'error', message: 'Workspace not found.'}}/>);

        expect(screen.queryByRole('button', {name: 'Retry'})).toBeNull();
        expect(screen.getByRole('alert').textContent).toContain('Workspace not found.');
    });

    it('invokes the provided retry action on click', () => {
        const onRetry = vi.fn();
        render(<ListStatus status={{state: 'error', message: 'boom', onRetry}}/>);

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(onRetry).toHaveBeenCalledTimes(1);
    });

    it('renders the back control with its label when provided', () => {
        const onBack = vi.fn();
        render(
            <ListStatus
                status={{state: 'error', message: 'boom'}}
                onBack={onBack}
                backLabel="Back to Sessions"
            />,
        );

        expect(screen.queryByRole('button', {name: 'Retry'})).toBeNull();
        fireEvent.click(screen.getByRole('button', {name: /Back to Sessions/i}));
        expect(onBack).toHaveBeenCalledTimes(1);
    });
});

describe('ListStatus empty and no-results states', () => {
    it('renders default content when no custom empty content is passed', () => {
        render(<ListStatus status={{state: 'empty'}}/>);

        // Omitted custom content must never degrade to a blank screen.
        expect(screen.getByRole('status').textContent).not.toBe('');
    });

    it('renders default content when no custom no-results content is passed', () => {
        render(<ListStatus status={{state: 'no-results'}}/>);

        expect(screen.getByRole('status').textContent).not.toBe('');
    });

    it('prefers the feature-specific content over the defaults', () => {
        render(
            <ListStatus
                status={{state: 'empty'}}
                emptyContent={<p>No sessions yet</p>}
                noResultsContent={<p>No sessions match your filter.</p>}
            />,
        );

        expect(screen.getByText('No sessions yet')).not.toBeNull();
        expect(screen.queryByText(/Nothing here yet/)).toBeNull();
    });

    it('renders nothing for the ready state', () => {
        const {container} = render(<ListStatus status={{state: 'ready'}}/>);

        expect(container.textContent).toBe('');
    });
});
