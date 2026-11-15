import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import ErrorView from '@/components/common/status-panel/ErrorView.tsx';

afterEach(cleanup);

describe('ErrorView', () => {
    it('renders title, description and actions', () => {
        const onRetry = vi.fn();
        render(
            <ErrorView
                title="Failed to load workspaces"
                description="Network request failed: connection refused"
                actions={<button type="button" onClick={onRetry}>Retry</button>}
            />,
        );

        expect(screen.getByRole('alert')).not.toBeNull();
        expect(screen.getByText('Failed to load workspaces')).not.toBeNull();
        expect(screen.getByText('Network request failed: connection refused')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));
        expect(onRetry).toHaveBeenCalledTimes(1);
    });

    it('renders without an actions area when none is supplied', () => {
        render(
            <ErrorView
                title="Workspace not found."
                description="This URL does not match an existing workspace."
            />,
        );

        expect(screen.getByRole('alert').textContent).toContain('Workspace not found.');
        expect(screen.getByRole('alert').textContent).toContain('does not match an existing workspace');
        expect(screen.queryByRole('button')).toBeNull();
    });
});
