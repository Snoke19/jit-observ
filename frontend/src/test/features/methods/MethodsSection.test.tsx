import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, type LoaderFunctionArgs, RouterProvider} from 'react-router';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import type {MethodsLoaderData} from '@/features/workbench/methods/methodsLoader.ts';
import type {CompiledMethodsStatistics, PaginationMeta} from '@/lib/api/types.ts';
import {seedMethod, seedReport} from './seeds.ts';

const fetchMock = vi.fn();

function seedStatistics(overrides: Partial<CompiledMethodsStatistics> = {}): CompiledMethodsStatistics {
    return {
        compiledMemberCount: 2,
        compilationCount: 3,
        emittedCount: 2,
        failedCount: 1,
        staleCount: 0,
        compilersCount: {C2: 2},
        compilationKindsCount: {OSR: 1},
        levelsCount: {LEVEL_4: 2},
        nativeBytesKnown: 2048,
        ...overrides,
    };
}

function reportResult(report: ReturnType<typeof seedReport>, pagination: Partial<PaginationMeta> = {}): MethodsLoaderData {
    return {
        kind: 'report',
        report,
        statistics: seedStatistics(),
        pagination: {
            limit: 50,
            offset: 0,
            total: report.methods.length,
            totalPages: report.methods.length > 0 ? 1 : 0,
            hasNext: false,
            hasPrevious: false,
            ...pagination,
        },
    };
}

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

function renderSection(
    loader: (args: LoaderFunctionArgs) => MethodsLoaderData | Promise<MethodsLoaderData>,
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
            .mockReturnValueOnce(reportResult(seedReport([seedMethod({methodName: 'recovered'})])));

        renderSection(loader);

        expect(await screen.findByText('The compiled-methods analysis needs a completed session report.')).not.toBeNull();
        expect(fetchMock).not.toHaveBeenCalled();

        fireEvent.click(screen.getByText('Retry'));

        expect(await screen.findByText('recovered')).not.toBeNull();
        expect(loader).toHaveBeenCalledTimes(2);
    });

    it('shows empty-session message when there are no matching methods and no filters are active', async () => {
        renderSection(() => reportResult(seedReport([])));

        expect(await screen.findByText('No compilation attempts were recorded for this session.')).not.toBeNull();
    });

    it('shows no-match message when methods is empty despite a non-empty total or active filters', async () => {
        renderSection(() => reportResult(seedReport([]), {total: 3, totalPages: 1}));
        expect(await screen.findByText('No methods match the current search and filters.')).not.toBeNull();

        cleanup();

        renderSection(
            () => reportResult(seedReport([])),
            '/workspaces/ws-1/sessions/sess-1/methods?search=missing',
        );
        expect(await screen.findByText('No methods match the current search and filters.')).not.toBeNull();
    });

    it('renders the statistics panel above the filter input and table for a populated report', async () => {
        const alpha = seedMethod({compileId: '1', methodName: 'zeta'});
        const beta = seedMethod({compileId: '2', methodName: 'alpha'});
        const report = seedReport([alpha, beta]);

        const {container} = renderSection(() => reportResult(report));

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        const compiledMethods = screen.getByText('Compiled methods');
        expect(compiledMethods).not.toBeNull();
        expect(screen.getByText('Compilation attempts')).not.toBeNull();
        expect(compiledMethods.compareDocumentPosition(screen.getByPlaceholderText('Search or filter by package...'))
            & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        const rows = Array.from(container.querySelectorAll('tbody tr'));
        expect(rows[0].textContent).toContain('zeta');
        expect(rows[1].textContent).toContain('alpha');
        expect(screen.getByText('Method').closest('button')).toBeNull();
    });

    it('shows the total matching count and page range instead of the page row count', async () => {
        const report = seedReport([
            seedMethod({compileId: '1', methodName: 'first'}),
            seedMethod({compileId: '2', methodName: 'second'}),
        ]);

        renderSection(() => reportResult(report, {
            limit: 2,
            offset: 0,
            total: 5,
            totalPages: 3,
            hasNext: true,
        }));

        expect(await screen.findByText('Showing 1–2 of 5')).not.toBeNull();
        const input = screen.getByPlaceholderText('Search or filter by package...');
        expect(input.parentElement?.textContent).toContain('5');
    });

    it('syncs package filter tokens and search query with URL search params', async () => {
        const method = seedMethod({compileId: '10', methodName: 'run'});
        const {router} = renderSection(
            () => reportResult(seedReport([method])),
            '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=com.demo&offset=50',
        );

        expect(await screen.findByTitle('com.demo')).not.toBeNull();
        const input = screen.getByPlaceholderText('Search or filter by package...') as HTMLInputElement;

        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));

        fireEvent.click(input);
        expect(await screen.findByTitle('java.lang')).not.toBeNull();
        fireEvent.click(screen.getByTitle('java.lang'));

        await waitFor(() => {
            expect(router.state.location.search).toContain('packageFilter=com.demo%2Cjava.lang');
            expect(router.state.location.search).not.toContain('offset=');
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

        renderSection(() => reportResult(seedReport([seedMethod()])));

        expect(await screen.findByText('Route Error')).not.toBeNull();
    });
});
