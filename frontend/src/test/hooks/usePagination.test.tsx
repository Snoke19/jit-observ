import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {createMemoryRouter, RouterProvider, useLocation} from 'react-router';
import {Pagination} from '@/components/common/Pagination.tsx';
import {usePagination} from '@/hooks/usePagination.ts';

const TOTAL = 35;

function Harness() {
    const location = useLocation();
    const params = new URLSearchParams(location.search);
    const limit = Number(params.get('limit') ?? 10);
    const offset = Number(params.get('offset') ?? 0);
    const pagination = usePagination({
        limit,
        offset,
        total: TOTAL,
        totalPages: Math.ceil(TOTAL / limit),
    });

    return (
        <div>
            <Pagination pagination={pagination}/>
            <button type="button" onClick={() => pagination.setPage(99)}>jump far</button>
            <button type="button" onClick={() => pagination.setLimit(9999)}>huge size</button>
            <output data-testid="search">{location.search}</output>
        </div>
    );
}

function renderHarness(initialEntry: string) {
    const router = createMemoryRouter(
        [{path: '/', element: <Harness/>}],
        {initialEntries: [initialEntry]},
    );
    render(<RouterProvider router={router}/>);
}

describe('usePagination and Pagination', () => {
    afterEach(cleanup);

    it('renders the range and navigates between pages while keeping other params', async () => {
        renderHarness('/?limit=10&offset=10&search=run');

        expect(await screen.findByText('Showing 11–20 of 35')).not.toBeNull();
        expect(screen.getByText('2 / 4')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Go to next page'}));

        expect(await screen.findByText('Showing 21–30 of 35')).not.toBeNull();
        expect(screen.getByText('3 / 4')).not.toBeNull();
        expect(screen.getByTestId('search').textContent).toBe('?limit=10&offset=20&search=run');

        fireEvent.click(screen.getByRole('button', {name: 'Go to previous page'}));

        expect(await screen.findByText('Showing 11–20 of 35')).not.toBeNull();
        expect(screen.getByTestId('search').textContent).toBe('?limit=10&offset=10&search=run');
    });

    it('disables navigation at the first and last pages and clamps a far page jump', async () => {
        renderHarness('/?limit=10&offset=0');

        expect((screen.getByRole('button', {name: 'Go to previous page'}) as HTMLButtonElement).disabled).toBe(true);

        fireEvent.click(screen.getByRole('button', {name: 'jump far'}));

        expect(await screen.findByText('Showing 31–35 of 35')).not.toBeNull();
        expect(screen.getByText('4 / 4')).not.toBeNull();
        expect((screen.getByRole('button', {name: 'Go to next page'}) as HTMLButtonElement).disabled).toBe(true);
        expect(screen.getByTestId('search').textContent).toBe('?limit=10&offset=30');
    });

    it('labels the rows-per-page select and resets to the first page', async () => {
        renderHarness('/?limit=10&offset=20');

        const select = screen.getByLabelText('Rows per page');
        expect(select).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'huge size'}));

        expect(await screen.findByText('Showing 1–35 of 35')).not.toBeNull();
        expect(screen.getByTestId('search').textContent).toBe('?limit=500');
    });
});
