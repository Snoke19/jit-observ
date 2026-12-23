import {act, cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {MethodsFilterInput} from '@/features/workbench/methods/view/MethodsFilterInput.tsx';

const fetchMock = vi.fn();

const DEFAULT_PACKAGE_COUNTS: Record<string, number> = {
    'com.demo.alpha': 12,
    'com.demo.beta': 8,
    'java.lang': 50,
    'java.util': 25,
};

function jsonResponse(data: unknown, status = 200): Response {
    return new Response(JSON.stringify(data), {
        status,
        headers: {'Content-Type': 'application/json'},
    });
}

function mockPackagesFetch(counts: Record<string, number> = DEFAULT_PACKAGE_COUNTS) {
    fetchMock.mockImplementation(async (input) => {
        const pathname = String(input).split('?')[0];
        if (pathname.endsWith('/methods-packages')) {
            return jsonResponse(counts);
        }
        return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
    });
}

type RenderOptions = {
    countVisible?: number;
    initialEntry?: string;
};

function renderInput({
                         countVisible = 42,
                         initialEntry = '/workspaces/ws-1/sessions/sess-1/methods',
                     }: RenderOptions = {}) {
    const router = createMemoryRouter(
        [
            {
                path: '/workspaces/:workspaceId/sessions/:sessionId/methods',
                Component: () => <MethodsFilterInput countVisible={countVisible}/>,
            },
        ],
        {initialEntries: [initialEntry]},
    );

    const view = render(<RouterProvider router={router}/>);
    return {router, ...view};
}

function getInput(): HTMLInputElement {
    return screen.getByPlaceholderText('Search or filter by package...') as HTMLInputElement;
}

function packageRequests(): number {
    return fetchMock.mock.calls.filter(([input]) =>
        String(input).split('?')[0].endsWith('/methods-packages'),
    ).length;
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
    mockPackagesFetch();
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

describe('MethodsFilterInput', () => {
    it('renders input, visible count, and selected package badges from the URL without fetching packages', () => {
        renderInput({
            initialEntry: '/workspaces/ws-1/sessions/sess-1/methods?search=compute&packageFilter=com.demo.alpha,java.lang',
            countVisible: 17,
        });

        expect(getInput().value).toBe('compute');
        expect(screen.getByText('17')).not.toBeNull();
        expect(screen.getByTitle('com.demo.alpha')).not.toBeNull();
        expect(screen.getByTitle('java.lang')).not.toBeNull();
        expect(screen.getByTitle('Remove package com.demo.alpha')).not.toBeNull();
        expect(screen.getByTitle('Remove package java.lang')).not.toBeNull();
        expect(packageRequests()).toBe(0);
    });

    it('loads packages on the first click of the search field and caches them', async () => {
        renderInput();

        expect(packageRequests()).toBe(0);

        fireEvent.click(getInput());
        await waitFor(() => expect(packageRequests()).toBe(1));
        expect(await screen.findByText('4 matching')).not.toBeNull();

        // Further interactions reuse the loaded packages.
        fireEvent.click(getInput());
        fireEvent.change(getInput(), {target: {value: 'java'}});
        expect(await screen.findByText('2 matching')).not.toBeNull();
        expect(packageRequests()).toBe(1);
    });

    it('shows a loading state in the popover while packages are being fetched', async () => {
        let resolvePackages!: (response: Response) => void;
        fetchMock.mockImplementation((input) => {
            if (String(input).split('?')[0].endsWith('/methods-packages')) {
                return new Promise<Response>((resolve) => {
                    resolvePackages = resolve;
                });
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });

        renderInput();
        fireEvent.click(getInput());

        expect(await screen.findByText('Loading packages…')).not.toBeNull();

        await act(async () => {
            resolvePackages(jsonResponse(DEFAULT_PACKAGE_COUNTS));
        });
        expect(await screen.findByText('4 matching')).not.toBeNull();
    });

    it('debounces the applied query by 300ms when typing', async () => {
        const {router} = renderInput();

        fireEvent.change(getInput(), {target: {value: 'worker'}});
        expect(getInput().value).toBe('worker');
        expect(router.state.location.search).toBe('');

        await waitFor(() => expect(router.state.location.search).toContain('search=worker'));
    });

    it('shows the clear button when draft or selected is non-empty and clears the URL on click', async () => {
        const {router} = renderInput();

        expect(screen.queryByTitle('Clear filters')).toBeNull();

        fireEvent.change(getInput(), {target: {value: 'abc'}});
        fireEvent.click(screen.getByTitle('Clear filters'));

        await waitFor(() => expect(router.state.location.search).toBe(''));
        expect(getInput().value).toBe('');
        expect(document.activeElement).toBe(getInput());

        cleanup();

        renderInput({initialEntry: '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=java.lang'});
        expect(screen.getByTitle('Clear filters')).not.toBeNull();
    });

    it('filters suggestions case-insensitively, excludes selected, and caps the visible list at 50', async () => {
        const manyCounts = Object.fromEntries(
            Array.from({length: 55}, (_, i) => [`com.pkg.item${String(i).padStart(2, '0')}`, i + 1]),
        );
        mockPackagesFetch(manyCounts);

        renderInput({
            initialEntry: '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=com.pkg.item00,com.pkg.item01',
        });

        fireEvent.click(getInput());
        expect(await screen.findByText('53 matching')).not.toBeNull();

        fireEvent.change(getInput(), {target: {value: 'COM.PKG'}});

        expect(screen.getByText('53 matching')).not.toBeNull();
        const optionNames = Array.from(document.querySelectorAll('[id*="-option-"] > span:first-child'))
            .map(el => el.textContent);
        expect(optionNames).toHaveLength(50);
        expect(optionNames).not.toContain('com.pkg.item00');
        expect(optionNames).not.toContain('com.pkg.item01');
        expect(optionNames[0]).toBe('com.pkg.item02');
        expect(optionNames[49]).toBe('com.pkg.item51');
    });

    it('navigates suggestions with ArrowDown, ArrowUp, and closes on Escape', async () => {
        renderInput();
        const input = getInput();

        fireEvent.click(input);
        expect(await screen.findByText('4 matching')).not.toBeNull();

        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(screen.getByTitle('com.demo.alpha').closest('div')!.className.split(' ')).toContain('bg-accent');

        fireEvent.keyDown(input, {key: 'ArrowDown'});
        expect(screen.getByTitle('com.demo.beta').closest('div')!.className.split(' ')).toContain('bg-accent');

        fireEvent.keyDown(input, {key: 'ArrowUp'});
        expect(screen.getByTitle('com.demo.alpha').closest('div')!.className.split(' ')).toContain('bg-accent');

        fireEvent.keyDown(input, {key: 'Escape'});
        expect(screen.queryByText('Packages')).toBeNull();

        fireEvent.keyDown(input, {key: 'ArrowUp'});
        expect(screen.getByText('Packages')).not.toBeNull();
        expect(screen.getByTitle('java.util').closest('div')!.className.split(' ')).toContain('bg-accent');
    });

    it('selects the highlighted suggestion on Enter, resets the draft, and cancels the pending query apply', async () => {
        const {router} = renderInput();
        const input = getInput();

        fireEvent.click(input);
        await screen.findByText('4 matching');

        fireEvent.change(input, {target: {value: 'java'}});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'ArrowDown'});
        fireEvent.keyDown(input, {key: 'Enter'});

        await waitFor(() => expect(router.state.location.search).toContain('packageFilter=java.util'));
        expect(input.value).toBe('');
        expect(screen.queryByText('Packages')).toBeNull();

        // The pending debounced query apply was cancelled by the selection.
        await act(async () => {
            await new Promise(resolve => setTimeout(resolve, 500));
        });
        expect(router.state.location.search).not.toContain('search=');
    });

    it('selects an exact match or first suggestion on Enter, and applies the raw query when nothing matches', async () => {
        const {router} = renderInput();
        const input = getInput();

        fireEvent.click(input);
        await screen.findByText('4 matching');

        fireEvent.change(input, {target: {value: 'java.lang'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        await waitFor(() => expect(router.state.location.search).toContain('packageFilter=java.lang'));

        fireEvent.change(input, {target: {value: 'beta'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        await waitFor(() => expect(router.state.location.search)
            .toContain('packageFilter=java.lang%2Ccom.demo.beta'));

        fireEvent.change(input, {target: {value: 'noSuchMethod'}});
        fireEvent.keyDown(input, {key: 'Enter'});
        await waitFor(() => expect(router.state.location.search).toContain('search=noSuchMethod'));
    });

    it('closes the popover without selecting when Enter is pressed for an already-selected exact package', async () => {
        const {router} = renderInput({
            initialEntry: '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=java.lang',
        });
        const input = getInput();

        fireEvent.click(input);
        await screen.findByText('3 matching');

        fireEvent.change(input, {target: {value: 'java.lang'}});
        fireEvent.keyDown(input, {key: 'Enter'});

        expect(screen.queryByText('Packages')).toBeNull();
        expect(router.state.location.search).toBe('?packageFilter=java.lang');
    });

    it('selects a suggestion on click and removes tokens via the badge button or Backspace', async () => {
        const {router} = renderInput({
            initialEntry: '/workspaces/ws-1/sessions/sess-1/methods?packageFilter=com.demo.alpha,java.lang',
        });
        const input = getInput();

        fireEvent.click(input);
        await screen.findByText('2 matching');

        fireEvent.click(screen.getByTitle('com.demo.beta'));
        await waitFor(() => expect(router.state.location.search)
            .toContain('packageFilter=com.demo.alpha%2Cjava.lang%2Ccom.demo.beta'));
        expect(screen.queryByText('Packages')).toBeNull();

        fireEvent.click(screen.getByTitle('Remove package com.demo.alpha'));
        await waitFor(() => expect(router.state.location.search)
            .toContain('packageFilter=java.lang%2Ccom.demo.beta'));
        expect(document.activeElement).toBe(input);

        fireEvent.keyDown(input, {key: 'Backspace'});
        await waitFor(() => expect(router.state.location.search).toBe('?packageFilter=java.lang'));
    });
});
