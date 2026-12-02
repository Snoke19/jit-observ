import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, RouterProvider} from 'react-router';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import type {MethodsLoaderData} from '@/features/workbench/methods/methodsLoader.ts';
import {seedMethod, seedReport} from './seeds.ts';

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

function renderSection(
    loader: () => MethodsLoaderData | Promise<MethodsLoaderData>,
    initialEntry = '/workspaces/ws-1/sessions/sess-1/methods',
) {
    const router = createMemoryRouter(
        [
            {
                path: '/workspaces/:workspaceId/sessions/:sessionId/methods',
                loader,
                Component: MethodsSection,
                errorElement: <div>Route Error</div>,
            },
        ],
        {initialEntries: [initialEntry]},
    );

    const view = render(<RouterProvider router={router}/>);
    return {router, ...view};
}

describe('MethodsSection', () => {
    beforeEach(() => {
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockReset();
        fetchMock.mockResolvedValue(jsonResponse({'com.demo': 2, 'java.lang': 5}));
    });

    afterEach(() => {
        cleanup();
        vi.unstubAllGlobals();
    });

    it('renders unavailable notice when report is unavailable and retries loader on click', async () => {
        const loader = vi.fn<() => MethodsLoaderData>()
            .mockReturnValueOnce({kind: 'unavailable'})
            .mockReturnValueOnce({kind: 'report', report: seedReport([seedMethod({methodName: 'recovered'})])});

        renderSection(loader);

        expect(await screen.findByText('The compiled-methods analysis needs a completed session report.')).not.toBeNull();
        expect(fetchMock).not.toHaveBeenCalled();

        fireEvent.click(screen.getByText('Retry'));

        expect(await screen.findByText('recovered')).not.toBeNull();
        expect(loader).toHaveBeenCalledTimes(2);
    });

    it('shows empty-session message when compilationCount is 0 and no filters are active', async () => {
        renderSection(() => ({kind: 'report', report: seedReport([], {compilationCount: 0})}));

        expect(await screen.findByText('No compilation attempts were recorded for this session.')).not.toBeNull();
    });

    it('shows no-match message when methods is empty with prior compilations or active filters', async () => {
        renderSection(() => ({kind: 'report', report: seedReport([], {compilationCount: 3})}));
        expect(await screen.findByText('No methods match the current search and filters.')).not.toBeNull();

        cleanup();

        renderSection(
            () => ({kind: 'report', report: seedReport([], {compilationCount: 0})}),
            '/workspaces/ws-1/sessions/sess-1/methods?search=missing',
        );
        expect(await screen.findByText('No methods match the current search and filters.')).not.toBeNull();
    });

    it('renders stats, filter input, and sortable table for a populated report', async () => {
        const alpha = seedMethod({compileId: '1', methodName: 'zeta'});
        const beta = seedMethod({compileId: '2', methodName: 'alpha'});
        const report = seedReport([alpha, beta]);

        const {container} = renderSection(() => ({kind: 'report', report}));

        expect(await screen.findByText('Compiled methods')).not.toBeNull();
        expect(screen.getByText('zeta')).not.toBeNull();
        expect(screen.getByText('alpha')).not.toBeNull();

        // Sort by Method ascending -> alpha before zeta
        fireEvent.click(screen.getByText('Method'));
        const rows = Array.from(container.querySelectorAll('tbody tr'));
        expect(rows[0].getAttribute('data-id')).toContain('alpha');
        expect(rows[1].getAttribute('data-id')).toContain('zeta');
    });

    it('syncs package filter tokens and search query with URL search params', async () => {
        const method = seedMethod({compileId: '10', methodName: 'run'});
        const {router} = renderSection(
            () => ({kind: 'report', report: seedReport([method])}),
            '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=com.demo',
        );

        expect(await screen.findByTitle('com.demo')).not.toBeNull();
        const input = screen.getByPlaceholderText('Search or filter by package...') as HTMLInputElement;

        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));

        fireEvent.click(input);
        expect(await screen.findByTitle('java.lang')).not.toBeNull();
        fireEvent.click(screen.getByTitle('java.lang'));

        await waitFor(() => {
            expect(router.state.location.search).toContain('packageFilter=com.demo%2Cjava.lang');
        });

        fireEvent.click(screen.getByTitle('Remove package com.demo'));
        await waitFor(() => {
            expect(router.state.location.search).toContain('packageFilter=java.lang');
        });

        fireEvent.click(screen.getByTitle('Clear filters'));
        await waitFor(() => {
            expect(router.state.location.search).toBe('');
        });
    });

    it('renders route error boundary when package options request fails', async () => {
        fetchMock.mockResolvedValue(jsonResponse({code: 'SESSION_NOT_FOUND', message: 'missing'}, 404));

        renderSection(() => ({kind: 'report', report: seedReport([seedMethod()])}));

        expect(await screen.findByText('Route Error')).not.toBeNull();
    });
});
