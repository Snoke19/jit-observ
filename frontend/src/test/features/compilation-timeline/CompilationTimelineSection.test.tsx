import {cleanup, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, RouterProvider} from 'react-router';
import CompilationTimelineSection from '@/features/workbench/compilation-timeline/CompilationTimelineSection.tsx';
import type {
    CompilationTimelineLoaderData
} from '@/features/workbench/compilation-timeline/compilationTimelineLoader.ts';
import type {CompilationTimelineEvent, MethodOption} from '@/lib/api/types.ts';

const chart = vi.hoisted(() => ({
    setOption: vi.fn(),
    resize: vi.fn(),
    dispose: vi.fn(),
}));

vi.mock('echarts/core', () => ({
    init: () => chart,
    use: vi.fn(),
}));

const optionsUrl = 'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/methods/options';
const optionsUrl2 = 'http://localhost:8080/api/workspaces/ws-1/sessions/sess-2/methods/options';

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

const events: CompilationTimelineEvent[] = [
    {
        type: 'QUEUE',
        timestampSeconds: 1,
        compileId: '10',
        method: options[0],
        compiler: null,
        compilationKind: null,
        level: null,
    },
    {
        type: 'NMETHOD',
        timestampSeconds: 1,
        compileId: '11',
        method: options[1],
        compiler: 'C2',
        compilationKind: 'OSR',
        level: 'LEVEL_4',
    },
    {
        type: 'NMETHOD',
        timestampSeconds: 3,
        compileId: '12',
        method: options[0],
        compiler: 'C1',
        compilationKind: null,
        level: 'LEVEL_3',
    },
    {
        type: 'QUEUE',
        timestampSeconds: 4,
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

type CapturedChartOption = {
    series?: Array<{ type?: unknown; data?: unknown[] }>;
};

function lastChartOption(): CapturedChartOption {
    const option = chart.setOption.mock.calls.at(-1)?.[0] as CapturedChartOption | undefined;
    if (!option) throw new Error('expected the chart to receive an option');
    return option;
}


describe('CompilationTimelineSection', () => {
    beforeEach(() => {
        vi.stubGlobal('ResizeObserver', undefined);
        vi.stubGlobal('fetch', fetchMock);
        fetchMock.mockReset();
        fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
            if (String(input) === optionsUrl || String(input) === optionsUrl2) return jsonResponse(options);
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected request'}, 500);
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
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(optionsUrl, expect.anything()));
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
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line', 'scatter']);
        });
        const selectedOption = lastChartOption();
        expect(selectedOption.series?.[0].data).toEqual([[1, 1], [1, 2], [3, 3], [4, 4]]);
        expect(selectedOption.series?.[1].data?.map(item => (item as { value?: unknown }).value))
            .toEqual([[1, 1], [3, 3]]);

        fireEvent.click(clearButton(selector)!);

        await waitFor(() => expect(selector.value).toBe(''));
        expect(screen.queryByRole('link', {name: /compute/})).toBeNull();
        expect(clearButton(selector)).toBeNull();
        expect(fetchMock).toHaveBeenCalledTimes(1);
        await waitFor(() => {
            expect(lastChartOption().series?.map(series => series.type)).toEqual(['line']);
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

    it('filters the combobox options as the user types', async () => {
        renderSection(() => ({kind: 'report', events}));

        const selector = await screen.findByLabelText('Method') as HTMLInputElement;
        await waitFor(() => expect(selector.hasAttribute('data-disabled')).toBe(false));

        openOptions(selector);
        fireEvent.change(selector, {target: {value: 'Beta'}});

        expect(await screen.findByRole('option', {name: /<init>\(\)/})).not.toBeNull();
        expect(screen.queryByRole('option', {name: /compute/})).toBeNull();

        fireEvent.change(selector, {target: {value: 'zzz-no-match'}});
        expect(await screen.findByText('No methods found.')).not.toBeNull();
    });

    it('drops the selected method when navigating to another session', async () => {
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
        expect(fetchMock).not.toHaveBeenCalledWith(optionsUrl2, expect.anything());
        openOptions(nextSelector);
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(optionsUrl2, expect.anything()));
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
        fetchMock.mockResolvedValue(jsonResponse([]));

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
