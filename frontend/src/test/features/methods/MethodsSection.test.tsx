import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, type LoaderFunctionArgs, RouterProvider} from 'react-router';
import MethodsSection from '@/features/workbench/methods/MethodsSection.tsx';
import MethodDetailsSection from '@/features/workbench/method-details/MethodDetailsSection.tsx';
import {methodLoader} from '@/features/workbench/method-details/methodLoader.ts';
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

const METHOD_INFO = {
    methodId: 'method-1',
    methodName: 'run',
    signature: 'example.Foo',
    returnTypeName: 'void',
    paramTypeNames: ['int'],
    modifiers: null,
    constructor: false,
    compilationTimelineEntries: [],
};

const BYTECODE_METRICS = {
    sizeBytes: null,
    instructionCount: null,
    exceptionHandlerCount: null,
    lineTableEntryCount: null,
    firstSourceLine: null,
    lastSourceLine: null,
};

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

/** Session-level metadata endpoints, loaded by useMethodsStatistics — not the loader. */
function mockMetadataFetch(statisticsResponse?: () => Response) {
    fetchMock.mockImplementation(async (input) => {
        const pathname = String(input).split('?')[0];
        if (pathname.endsWith('/methods/statistics')) {
            return statisticsResponse ? statisticsResponse() : jsonResponse(seedStatistics());
        }
        if (pathname.endsWith('/methods-packages')) {
            return jsonResponse({'java.lang': 5, 'com.demo': 2});
        }
        if (pathname.endsWith('/methods/method-1/bytecode-stat')) {
            return jsonResponse(BYTECODE_METRICS);
        }
        if (pathname.endsWith('/methods/method-1')) {
            return jsonResponse(METHOD_INFO);
        }
        return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
    });
}

function reportResult(report: ReturnType<typeof seedReport>, pagination: Partial<PaginationMeta> = {}): MethodsLoaderData {
    return {
        report,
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
                children: [
                    {
                        path: ':methodId',
                        loader: methodLoader,
                        Component: MethodDetailsSection,
                        errorElement: <div>Route Error</div>,
                    },
                ],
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
        mockMetadataFetch();
    });

    afterEach(() => {
        cleanup();
        vi.unstubAllGlobals();
    });

    it('renders the methods list with statistics as metadata and packages fetched on first search-field click', async () => {
        const alpha = seedMethod({compileId: '1', methodName: 'zeta'});
        const beta = seedMethod({compileId: '2', methodName: 'alpha'});
        const report = seedReport([alpha, beta]);

        const {container} = renderSection(() => reportResult(report));

        expect(await screen.findByPlaceholderText('Search or filter by package...')).not.toBeNull();
        expect(await screen.findByText('Compilation attempts')).not.toBeNull();

        const rows = Array.from(container.querySelectorAll('tbody tr'));
        expect(rows[0].textContent).toContain('zeta');
        expect(rows[1].textContent).toContain('alpha');

        // Statistics load as session metadata; package options stay lazy until
        // the first interaction with the search field.
        let paths = fetchMock.mock.calls.map(([input]) => String(input).split('?')[0]);
        expect(paths.some(path => path.endsWith('/methods/statistics'))).toBe(true);
        expect(paths.some(path => path.endsWith('/methods-packages'))).toBe(false);

        fireEvent.click(screen.getByPlaceholderText('Search or filter by package...'));
        await waitFor(() => {
            paths = fetchMock.mock.calls.map(([input]) => String(input).split('?')[0]);
            expect(paths.some(path => path.endsWith('/methods-packages'))).toBe(true);
        });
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

    it('toggles server-side sorting from the column headers and resets pagination', async () => {
        const {router} = renderSection(
            () => reportResult(seedReport([seedMethod({methodName: 'run'})])),
            '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=com.demo&limit=20&offset=40',
        );

        const iicountButton = await screen.findByRole('button', {name: 'iicount'});
        const iicountHeader = iicountButton.closest('th')!;
        expect(iicountHeader.getAttribute('aria-sort')).toBe('none');
        expect(iicountHeader.querySelector('svg')).toBeNull();

        fireEvent.click(iicountButton);

        await waitFor(() => {
            const params = new URLSearchParams(router.state.location.search);
            expect(params.get('sort')).toBe('iicount');
            expect(params.get('direction')).toBe('desc');
            expect(params.get('packageFilter')).toBe('com.demo');
            expect(params.get('limit')).toBe('20');
            expect(params.has('offset')).toBe(false);
        });
        await waitFor(() => {
            const header = screen.getByRole('button', {name: 'iicount'}).closest('th')!;
            expect(header.getAttribute('aria-sort')).toBe('descending');
            expect(header.querySelector('svg')).not.toBeNull();
        });

        fireEvent.click(screen.getByRole('button', {name: 'iicount'}));
        await waitFor(() => {
            expect(new URLSearchParams(router.state.location.search).get('direction')).toBe('asc');
        });
        await waitFor(() => {
            expect(screen.getByRole('button', {name: 'iicount'}).closest('th')!.getAttribute('aria-sort'))
                .toBe('ascending');
        });

        fireEvent.click(screen.getByRole('button', {name: 'Compile Id'}));
        await waitFor(() => {
            const params = new URLSearchParams(router.state.location.search);
            expect(params.get('sort')).toBe('compileId');
            expect(params.get('direction')).toBe('asc');
        });
    });

    it('renders MethodDetailsSection for a nested method route instead of the list', async () => {
        renderSection(
            () => reportResult(seedReport([seedMethod({methodName: 'run'})])),
            '/workspaces/ws-1/sessions/sess-1/methods/method-1',
        );

        expect(await screen.findByRole('heading', {name: 'Method Details'})).not.toBeNull();
        expect(screen.queryByPlaceholderText('Search or filter by package...')).toBeNull();
    });

    it('surfaces metadata loading errors through the route error boundary', async () => {
        mockMetadataFetch(() => jsonResponse({code: 'INTERNAL_ERROR', message: 'statistics exploded'}, 500));

        renderSection(() => reportResult(seedReport([seedMethod({methodName: 'run'})])));

        expect(await screen.findByText('Route Error')).not.toBeNull();
    });
});
