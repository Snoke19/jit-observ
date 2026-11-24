import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {createMemoryRouter, Link, RouterProvider} from 'react-router';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {useTableRowNavigation} from '@/hooks/useTableRowNavigation.ts';

function Harness({destination}: { destination: string }) {
    const handleRowClick = useTableRowNavigation(destination);

    return (
        <table>
            <tbody>
            <tr onClick={handleRowClick}>
                <td>
                    <Link to="/link-destination">
                        <span>link text</span>
                    </Link>
                </td>
                <td>
                    <button type="button" id="action-button">
                        <span>button text</span>
                    </button>
                </td>
                <td><span>plain cell</span></td>
            </tr>
            </tbody>
        </table>
    );
}

function renderHarness(destination = '/row-destination') {
    const router = createMemoryRouter(
        [
            {path: '/row-destination', Component: () => <p>row destination reached</p>},
            {path: '/link-destination', Component: () => <p>link destination reached</p>},
            {path: '*', Component: () => <Harness destination={destination}/>},
        ],
        {initialEntries: ['/workspaces']},
    );
    render(<RouterProvider router={router}/>);
}

afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
});

describe('useTableRowNavigation', () => {
    it('navigates to the supplied destination when a plain cell is clicked', async () => {
        renderHarness();

        fireEvent.click(screen.getByText('plain cell'));

        expect(await screen.findByText('row destination reached')).not.toBeNull();
    });

    it('navigates when a click starts on a nested element of a plain cell', async () => {
        renderHarness();

        fireEvent.click(screen.getByText('plain cell'));
        expect(await screen.findByText('row destination reached')).not.toBeNull();
    });

    it('lets the link navigate instead of the row when the link is clicked', async () => {
        renderHarness();

        fireEvent.click(screen.getByText('link text'));

        // The link's own destination — proof the row handler did not fire.
        expect(await screen.findByText('link destination reached')).not.toBeNull();
        expect(screen.queryByText('row destination reached')).toBeNull();
    });

    it('does not navigate when a button inside the row is clicked', () => {
        renderHarness();

        fireEvent.click(screen.getByRole('button', {name: 'button text'}));

        expect(screen.queryByText('row destination reached')).toBeNull();
        expect(screen.queryByText('link destination reached')).toBeNull();
    });

    it('ignores clicks on nested elements inside links and buttons', async () => {
        renderHarness();

        // Nested inside the button: the button owns the click, the row must
        // not navigate even though the target is not the button itself.
        fireEvent.click(screen.getByText('button text'));
        expect(screen.queryByText('row destination reached')).toBeNull();

        // Nested inside the link: the link owns the click.
        fireEvent.click(screen.getByText('link text'));
        expect(await screen.findByText('link destination reached')).not.toBeNull();
        expect(screen.queryByText('row destination reached')).toBeNull();
    });

    it('does not navigate when the click ends a text selection', async () => {
        renderHarness();

        const selection = vi.spyOn(window, 'getSelection');
        selection.mockReturnValue({toString: () => 'selected text'} as Selection);
        try {
            fireEvent.click(screen.getByText('plain cell'));
            expect(screen.queryByText('row destination reached')).toBeNull();
        } finally {
            selection.mockRestore();
        }

        // With no active selection the row navigates as usual.
        fireEvent.click(screen.getByText('plain cell'));
        expect(await screen.findByText('row destination reached')).not.toBeNull();
    });

    it('uses the exact destination supplied to the hook', async () => {
        renderHarness('/link-destination');

        fireEvent.click(screen.getByText('plain cell'));

        expect(await screen.findByText('link destination reached')).not.toBeNull();
        expect(screen.queryByText('row destination reached')).toBeNull();
    });
});
