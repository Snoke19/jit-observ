import {cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, RouterProvider} from 'react-router';
import CompilationTimelineSection from '@/features/workbench/compilation-timeline/CompilationTimelineSection.tsx';
import type {
    CompilationTimelineLoaderData
} from '@/features/workbench/compilation-timeline/compilationTimelineLoader.ts';
import type {CompilationTimelineEvent, MethodOption, PagedMethodOptions,} from '@/lib/api/types.ts';

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
}));

const baseOptionsUrl = (sessionId = 'sess-1') =>
    `http://localhost:8080/api/workspaces/ws-1/sessions/${sessionId}/methods/options`;

function optionsUrl(sessionId = 'sess-1', params: { search?: string; limit?: number; offset?: number } = {}) {
    const query = new URLSearchParams();
    if (params.search) query.set('search', params.search);
    query.set('limit', String(params.limit ?? 20));
    query.set('offset', String(params.offset ?? 0));
    return `${baseOptionsUrl(sessionId)}?${query.toString()}`;
}

const options: MethodOption[] = [
    {
        methodId: 'm-1',
        methodName: 'compute',
        signature: 'com.demo.Alpha',
        returnTypeName: 'int',
        paramTypeNames: ['int'],
    },
    {
        methodId: 'm-2',
        methodName: '<init>',
        signature: 'com.demo.Beta',
        returnTypeName: 'void',
        paramTypeNames: [],
    },
];

function makeOptions(count: number, start = 1): MethodOption[] {
    return Array.from({length: count}, (_, index) => {
        const n = start + index;
        return {
            methodId: `m-${n}`,
            methodName: `compute${n}`,
            signature: `com.demo.Class${n}`,
            returnTypeName: 'int',
            paramTypeNames: ['int'],
        };
    });
}

function pagedOptions(
    data: MethodOption[],
    page: { limit?: number; offset?: number; total?: number; hasNext?: boolean } = {},
): PagedMethodOptions {
    const limit = page.limit ?? 20;
    const offset = page.offset ?? 0;
    const total = page.total ?? data.length;
    return {
        data,
        pagination: {
            limit,
            offset,
            total,
            totalPages: total === 0 ? 0 : Math.ceil(total / limit),
            hasNext: page.hasNext ?? offset + data.length < total,
            hasPrevious: offset > 0,
        },
    };
}

const events: CompilationTimelineEvent[] = [
    {
        type: 'QUEUE',
        timestampMillis: 1000,
        compileId: '10',
        method: options[0],
        compiler: null,
        compilationKind: null,
        level: null,
    },
    {
        type: 'NMETHOD',
        timestampMillis: 1000,
        compileId: '11',
        method: options[1],
        compiler: 'C2',
        compilationKind: 'OSR',
        level: 'LEVEL_4',
    },
    {
        type: 'NMETHOD',
        timestampMillis: 3000,
        compileId: '12',
        method: options[0],
        compiler: 'C1',
        compilationKind: null,
        level: 'LEVEL_3',
    },
    {
        type: 'QUEUE',
        timestampMillis: 4000,
        compileId: '13',
        method: null,
        compiler: null,
        compilationKind: null,
        level: null,
    },
];

const fetchMock = vi.fn();

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {status, headers: {'Content-Type': 'application/json'}});
}

function unexpectedRequest(): Response {
    return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected request'}, 500);
}

function renderSection(loader: () => CompilationTimelineLoaderData) {
    const router = createMemoryRouter(
        [
            {
                path: '/workspaces/:workspaceId/sessions/:sessionId/compilation-timeline',
                loader,
                Component: CompilationTimelineSection,
                errorElement: <div>Route Error</div>,
            },
            {
                path: '/workspaces/:workspaceId/sessions/:sessionId/methods/:methodId',
                Component: () => <div>Method Details Stub</div>,
            },
        ],
        {initialEntries: ['/workspaces/ws-1/sessions/sess-1/compilation-timeline']},
    );

    return {...render(<RouterProvider router={router}/>), router};
}

// The combobox popup opens from its trigger button, not from clicking the input.
function openOptions(selector: HTMLElement) {
    fireEvent.click(selector.closest('[data-slot="input-group"]')!.querySelector('button')!);
}

// The built-in clear button has no accessible name, so tests address it by slot.
function clearButton(selector: HTMLElement): HTMLElement | null {
    return selector.closest('[data-slot="input-group"]')?.querySelector('[data-slot="combobox-clear"]') ?? null;
}

function scrollListToBottom() {
    const list = screen.getByRole('listbox');
    Object.defineProperty(list, 'scrollHeight', {configurable: true, value: 1000});
    Object.defineProperty(list, 'clientHeight', {configurable: true, value: 300});
    Object.defineProperty(list, 'scrollTop', {configurable: true, writable: true, value: 700});
    fireEvent.scroll(list);
}

function deferred<T>() {
    let resolve!: (value: T) => void;
    let reject!: (reason?: unknown) => void;
    const promise = new Promise<T>((res, rej) => {
        resolve = res;
        reject = rej;
    });
    return {promise, resolve, reject};
}

type CapturedChartOption = {
    series?: Array<{ type?: unknown; data?: unknown[] }>;
};

function lastChartOption(): CapturedChartOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as CapturedChartOption | undefined;
    if (!option) throw new Error('expected the chart to receive an option');
    return option;
}


describe('CompilationTimelineSection', {timeout: 15000}, () => {
    beforeEach(() => {
        vi.stubGlobal('ResizeObserver', undefined);
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockReset();
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1') || url === optionsUrl('sess-2')) {
                return jsonResponse(pagedOptions(options));
            }
            return unexpectedRequest();
        });
        chart.setOption.mockClear();
    });

    afterEach(() => {
        cleanup();
        vi.unstubAllGlobals();
    });

    it('selects a method in the combobox and clears it', async () => {
        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        expect(fetchMock).not.toHaveBeenCalled();
        expect(clearButton(selector)).toBeNull();
        expect(screen.queryByRole('link', {name: /compute/})).toBeNull();

        openOptions(selector);
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(optionsUrl(), expect.anything()));
        const computeOption = await screen.findByRole('option', {name: /compute\(int\)/});
        expect(computeOption.textContent).toContain('com.demo.');
        expect(computeOption.textContent).toContain('Alpha');
        expect(screen.getByRole('option', {name: /<init>\(\)/})).not.toBeNull();
        const optionElements = screen.getAllByRole('option');
        // Duplicate m-1 events and the method-less event do not add selector options.
        expect(optionElements).toHaveLength(2);
        expect(optionElements[0].textContent).toContain('compute(int)');
        expect(optionElements[1].textContent).toContain('<init>()');
        fireEvent.click(computeOption);

        await waitFor(() => expect(selector.value).toContain('compute'));
        const methodLink = await screen.findByRole('link', {name: /compute/});
        expect(methodLink.getAttribute('href')).toBe('/workspaces/ws-1/sessions/sess-1/methods/m-1');
        expect(methodLink.textContent).toContain('int');
        expect(methodLink.textContent).toContain('compute(int)');
        expect(methodLink.textContent).toContain('com.demo.');
        expect(methodLink.textContent).toContain('Alpha');
        expect(methodLink.textContent).toContain('View method details');
        // The link sits directly below the heading, before the chart.
        const heading = screen.getByRole('heading', {name: 'Compilation Timeline'});
        expect(heading.compareDocumentPosition(methodLink) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();

        await waitFor(() => {
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line', 'scatter', 'scatter']);
        });
        const selectedOption = lastChartOption();
        expect(selectedOption.series?.[0].data).toEqual([[1, 1], [1, 2], [3, 3], [4, 4]]);
        expect(selectedOption.series?.[2].data?.map(item => (item as { value?: unknown }).value))
            .toEqual([[1, 1], [3, 3]]);

        fireEvent.click(clearButton(selector)!);

        await waitFor(() => expect(selector.value).toBe(''));
        expect(screen.queryByRole('link', {name: /compute/})).toBeNull();
        expect(clearButton(selector)).toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(1);
        await waitFor(() => {
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line', 'scatter']);
        });
        expect(lastChartOption().series?.[0].data).toEqual([[1, 1], [1, 2], [3, 3], [4, 4]]);
    });

    it('navigates to method details when the selected method card is clicked', async () => {
        const {router} = renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        fireEvent.click(await screen.findByRole('option', {name: /compute\(int\)/}));
        const card = await screen.findByRole('link', {name: /compute/});

        // Clicking the card interior (the method name), not a nested control, navigates.
        fireEvent.click(within(card).getByText('compute'));

        expect(await screen.findByText('Method Details Stub')).toBeTruthy();
        expect(router.state.location.pathname).toBe('/workspaces/ws-1/sessions/sess-1/methods/m-1');
        expect(card.getAttribute('href')).toBe('/workspaces/ws-1/sessions/sess-1/methods/m-1');
    });

    it('searches on the server and treats blank search as no filter', async () => {
        const betaOption: MethodOption = {
            methodId: 'm-beta',
            methodName: 'betaMatch',
            signature: 'com.demo.Beta',
            returnTypeName: 'void',
            paramTypeNames: [],
        };
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) return jsonResponse(pagedOptions(options));
            if (url === optionsUrl('sess-1', {search: 'Beta'})) return jsonResponse(pagedOptions([betaOption]));
            return unexpectedRequest();
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        await waitFor(() => expect(selector.hasAttribute('data-disabled')).toBe(false));
        openOptions(selector);
        await screen.findByRole('option', {name: /compute\(int\)/});

        fireEvent.change(selector, {target: {value: 'Beta'}});

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(optionsUrl('sess-1', {search: 'Beta'}), expect.anything()));
        expect(await screen.findByRole('option', {name: /betaMatch/})).not.toBeNull();
        expect(screen.queryByRole('option', {name: /compute\(int\)/})).toBeNull();

        fireEvent.change(selector, {target: {value: '   '}});

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(optionsUrl('sess-1'), expect.anything()));
        expect(await screen.findByRole('option', {name: /compute\(int\)/})).not.toBeNull();
        expect(screen.queryByRole('option', {name: /betaMatch/})).toBeNull();
    });

    it('debounces search requests and only fetches the final term', async () => {
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            if (String(input).startsWith(baseOptionsUrl())) return jsonResponse(pagedOptions(options));
            return unexpectedRequest();
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        await screen.findByRole('option', {name: /compute\(int\)/});
        expect(fetchMock).toHaveBeenCalledTimes(1);

        fireEvent.change(selector, {target: {value: 'B'}});
        fireEvent.change(selector, {target: {value: 'Be'}});
        fireEvent.change(selector, {target: {value: 'Bet'}});
        expect(fetchMock).toHaveBeenCalledTimes(1);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {search: 'Bet'}),
            expect.anything(),
        ));
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(fetchMock).not.toHaveBeenCalledWith(optionsUrl('sess-1', {search: 'B'}), expect.anything());
        expect(fetchMock).not.toHaveBeenCalledWith(optionsUrl('sess-1', {search: 'Be'}), expect.anything());
    });

    it('ignores stale search responses after the search term changes', async () => {
        const staleRequest = deferred<Response>();
        const freshRequest = deferred<Response>();
        const staleOption: MethodOption = {
            methodId: 'm-stale',
            methodName: 'staleResult',
            signature: 'com.demo.Stale',
            returnTypeName: 'void',
            paramTypeNames: [],
        };
        const freshOption: MethodOption = {
            methodId: 'm-fresh',
            methodName: 'freshResult',
            signature: 'com.demo.Fresh',
            returnTypeName: 'void',
            paramTypeNames: [],
        };
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) return Promise.resolve(jsonResponse(pagedOptions(options)));
            if (url === optionsUrl('sess-1', {search: 'first'})) return staleRequest.promise;
            if (url === optionsUrl('sess-1', {search: 'second'})) return freshRequest.promise;
            return Promise.resolve(unexpectedRequest());
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        await screen.findByRole('option', {name: /compute\(int\)/});

        fireEvent.change(selector, {target: {value: 'first'}});
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {search: 'first'}),
            expect.anything(),
        ));

        fireEvent.change(selector, {target: {value: 'second'}});
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {search: 'second'}),
            expect.anything(),
        ));

        freshRequest.resolve(jsonResponse(pagedOptions([freshOption])));
        expect(await screen.findByRole('option', {name: /freshResult/})).not.toBeNull();

        staleRequest.resolve(jsonResponse(pagedOptions([staleOption])));
        await new Promise(resolve => setTimeout(resolve, 0));
        expect(screen.getByRole('option', {name: /freshResult/})).not.toBeNull();
        expect(screen.queryByRole('option', {name: /staleResult/})).toBeNull();
    });

    it('loads the next page at the bottom, appends it, and stops at the final page', async () => {
        const firstPage = makeOptions(20);
        const lastOption = makeOptions(1, 21)[0];
        const nextPageRequest = deferred<Response>();
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) {
                return Promise.resolve(jsonResponse(pagedOptions(firstPage, {offset: 0, total: 21, hasNext: true})));
            }
            if (url === optionsUrl('sess-1', {offset: 20})) return nextPageRequest.promise;
            return Promise.resolve(unexpectedRequest());
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        await screen.findByRole('option', {name: /compute1\(int\)/});
        expect(screen.getAllByRole('option')).toHaveLength(20);

        scrollListToBottom();
        scrollListToBottom();
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {offset: 20}),
            expect.anything(),
        ));
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(screen.getByText('Loading more methods…')).not.toBeNull();

        nextPageRequest.resolve(jsonResponse(pagedOptions([lastOption], {offset: 20, total: 21, hasNext: false})));

        expect(await screen.findByRole('option', {name: /compute21\(int\)/})).not.toBeNull();
        expect(screen.getAllByRole('option')).toHaveLength(21);
        expect(screen.getByRole('option', {name: /compute1\(int\)/})).not.toBeNull();

        scrollListToBottom();
        await new Promise(resolve => setTimeout(resolve, 0));
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('keeps loaded options after a next-page failure and lets the user retry', async () => {
        const firstPage = makeOptions(20);
        const lastOption = makeOptions(1, 21)[0];
        let nextPageAttempts = 0;
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) {
                return Promise.resolve(jsonResponse(pagedOptions(firstPage, {offset: 0, total: 21, hasNext: true})));
            }
            if (url === optionsUrl('sess-1', {offset: 20})) {
                nextPageAttempts += 1;
                if (nextPageAttempts === 1) {
                    return Promise.resolve(jsonResponse({code: 'INTERNAL_ERROR', message: 'boom'}, 500));
                }
                return Promise.resolve(jsonResponse(pagedOptions([lastOption], {
                    offset: 20,
                    total: 21,
                    hasNext: false
                })));
            }
            return Promise.resolve(unexpectedRequest());
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        await screen.findByRole('option', {name: /compute1\(int\)/});

        scrollListToBottom();

        const alert = await screen.findByRole('alert');
        expect(alert.textContent).toContain('Failed to load more methods');
        expect(screen.getAllByRole('option')).toHaveLength(20);
        expect(screen.getByRole('option', {name: /compute1\(int\)/})).not.toBeNull();

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(await screen.findByRole('option', {name: /compute21\(int\)/})).not.toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getAllByRole('option')).toHaveLength(21);
        expect(nextPageAttempts).toBe(2);
    });

    it('resets the offset and replaces loaded options when the search term changes', async () => {
        const firstPage = makeOptions(20);
        const secondPageOption = makeOptions(1, 21)[0];
        const searchOption: MethodOption = {
            methodId: 'm-search',
            methodName: 'betaMatch',
            signature: 'com.demo.Beta',
            returnTypeName: 'void',
            paramTypeNames: [],
        };
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) {
                return jsonResponse(pagedOptions(firstPage, {offset: 0, total: 21, hasNext: true}));
            }
            if (url === optionsUrl('sess-1', {offset: 20})) {
                return jsonResponse(pagedOptions([secondPageOption], {offset: 20, total: 21, hasNext: false}));
            }
            if (url === optionsUrl('sess-1', {search: 'Beta'})) return jsonResponse(pagedOptions([searchOption]));
            return unexpectedRequest();
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        await screen.findByRole('option', {name: /compute1\(int\)/});
        scrollListToBottom();
        await screen.findByRole('option', {name: /compute21\(int\)/});

        fireEvent.change(selector, {target: {value: 'Beta'}});

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {search: 'Beta'}),
            expect.anything(),
        ));
        expect(await screen.findByRole('option', {name: /betaMatch/})).not.toBeNull();
        expect(screen.getAllByRole('option')).toHaveLength(1);
        expect(screen.queryByRole('option', {name: /compute1\(int\)/})).toBeNull();
    });

    it('keeps the selected method stable across search changes and clearing restores the timeline', async () => {
        const betaOption: MethodOption = {
            methodId: 'm-beta',
            methodName: 'betaMatch',
            signature: 'com.demo.Beta',
            returnTypeName: 'void',
            paramTypeNames: [],
        };
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) return jsonResponse(pagedOptions(options));
            if (url === optionsUrl('sess-1', {search: 'Beta'})) return jsonResponse(pagedOptions([betaOption]));
            return unexpectedRequest();
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        fireEvent.click(await screen.findByRole('option', {name: /compute\(int\)/}));
        const methodLink = await screen.findByRole('link', {name: /compute/});
        await waitFor(() => {
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line', 'scatter', 'scatter']);
        });

        openOptions(selector);
        fireEvent.change(selector, {target: {value: 'Beta'}});
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {search: 'Beta'}),
            expect.anything(),
        ));
        expect(await screen.findByRole('option', {name: /betaMatch/})).not.toBeNull();
        expect(screen.queryByRole('option', {name: /compute\(int\)/})).toBeNull();

        expect(methodLink.isConnected).toBe(true);
        expect(methodLink.getAttribute('href')).toBe('/workspaces/ws-1/sessions/sess-1/methods/m-1');
        expect(methodLink.textContent).toContain('compute(int)');
        await waitFor(() => {
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line', 'scatter', 'scatter']);
        });
        expect(lastChartOption().series?.[2].data?.map(item => (item as { value?: unknown }).value))
            .toEqual([[1, 1], [3, 3]]);
        expect(clearButton(selector)).not.toBeNull();

        fireEvent.click(clearButton(selector)!);

        await waitFor(() => expect(screen.queryByRole('link', {name: /compute/})).toBeNull());
        await waitFor(() => {
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line', 'scatter']);
        });
        expect(lastChartOption().series?.[0].data).toEqual([[1, 1], [1, 2], [3, 3], [4, 4]]);
    });

    it('shows empty search results while keeping the selector usable', async () => {
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) return jsonResponse(pagedOptions(options));
            if (url === optionsUrl('sess-1', {search: 'zzz'})) return jsonResponse(pagedOptions([]));
            return unexpectedRequest();
        });

        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        openOptions(selector);
        await screen.findByRole('option', {name: /compute\(int\)/});

        fireEvent.change(selector, {target: {value: 'zzz'}});

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            optionsUrl('sess-1', {search: 'zzz'}),
            expect.anything(),
        ));
        expect(await screen.findByText('No methods found.')).not.toBeNull();
        expect(screen.getByLabelText('Method')).not.toBeNull();
        expect(screen.queryByRole('option')).toBeNull();
    });

    it('drops the selected method and resets options when navigating to another session', async () => {
        const session2Option: MethodOption = {
            methodId: 'm-other',
            methodName: 'otherMethod',
            signature: 'com.demo.Other',
            returnTypeName: 'void',
            paramTypeNames: [],
        };
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            const url = String(input);
            if (url === optionsUrl('sess-1')) return jsonResponse(pagedOptions(options));
            if (url === optionsUrl('sess-2')) return jsonResponse(pagedOptions([session2Option]));
            return unexpectedRequest();
        });

        const {router} = renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        await waitFor(() => expect(selector.hasAttribute('data-disabled')).toBe(false));
        openOptions(selector);
        fireEvent.click(await screen.findByRole('option', {name: /compute\(int\)/}));
        await waitFor(() => expect(clearButton(selector)).not.toBeNull());

        await router.navigate('/workspaces/ws-1/sessions/sess-2/compilation-timeline');

        await waitFor(() => expect(clearButton(screen.getByLabelText('Method'))).toBeNull());
        const nextSelector = screen.getByLabelText('Method') as HTMLInputElement;
        expect(nextSelector.value).toBe('');
        // The new session's options fetch lazily on open, not on navigation.
        expect(fetchMock).not.toHaveBeenCalledWith(optionsUrl('sess-2'), expect.anything());
        openOptions(nextSelector);
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(optionsUrl('sess-2'), expect.anything()));
        expect(await screen.findByRole('option', {name: /otherMethod/})).not.toBeNull();
        expect(screen.queryByRole('option', {name: /compute\(int\)/})).toBeNull();
    });

    it('loads options only after opening and shows a loading placeholder meanwhile', async () => {
        fetchMock.mockImplementation(() => new Promise(() => {
        }));

        renderSection(() => ({kind: 'report', events: []}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        expect(fetchMock).not.toHaveBeenCalled();
        expect(selector.placeholder).toBe('Search methods…');

        openOptions(selector);

        expect(await screen.findByPlaceholderText('Loading methods\u2026')).not.toBeNull();
        // The open dropdown shows the loading message, not the empty-state message.
        expect(await screen.findByText('Loading methods\u2026')).not.toBeNull();
        expect(screen.queryByText('No methods found.')).toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('keeps the timeline usable when method options cannot be loaded', async () => {
        fetchMock.mockResolvedValue(jsonResponse({code: 'REPORT_READ_FAILED', message: 'Report not found'}, 404));

        renderSection(() => ({kind: 'report', events: []}));

        expect(await screen.findByRole('heading', {name: 'Compilation Timeline'})).not.toBeNull();
        expect(fetchMock).not.toHaveBeenCalled();
        openOptions(screen.getByLabelText('Method'));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
        await waitFor(() => expect(screen.queryByLabelText('Method')).toBeNull());
        expect(screen.queryByText('Route Error')).toBeNull();
    });

    it('keeps a disabled selector visible when options fail for another reason', async () => {
        fetchMock.mockResolvedValue(jsonResponse({code: 'INTERNAL_ERROR', message: 'boom'}, 500));

        renderSection(() => ({kind: 'report', events: []}));

        const selector = await screen.findByLabelText('Method');
        openOptions(selector);
        await waitFor(() => expect(selector.hasAttribute('data-disabled')).toBe(true));
        expect(await screen.findByPlaceholderText('Methods unavailable')).not.toBeNull();
        expect(screen.queryByText('Route Error')).toBeNull();
    });

    it('shows no selector when the report lists no methods', async () => {
        fetchMock.mockResolvedValue(jsonResponse(pagedOptions([])));

        renderSection(() => ({kind: 'report', events: []}));

        openOptions(await screen.findByLabelText('Method'));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
        await waitFor(() => expect(screen.queryByLabelText('Method')).toBeNull());
    });

    it('does not request method options for an unavailable report', async () => {
        renderSection(() => ({kind: 'unavailable'}));

        expect(await screen.findByText('The compilation timeline needs a completed session report.')).not.toBeNull();
        expect(fetchMock).not.toHaveBeenCalled();
    });
});
