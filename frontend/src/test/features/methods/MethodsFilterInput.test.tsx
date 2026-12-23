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

    it('resets packages on session change and loads them for the new session', async () => {
        fetchMock.mockImplementation(async (input) => {
            const url = String(input);
            if (url.includes('/sess-1/') && url.endsWith('/methods-packages')) {
                return jsonResponse(DEFAULT_PACKAGE_COUNTS);
            }
            if (url.includes('/sess-2/') && url.endsWith('/methods-packages')) {
                return jsonResponse({'org.example': 7});
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });

        const {router} = renderInput(); // session A (sess-1)

        // Session A packages load lazily on first click.
        fireEvent.click(getInput());
        expect(await screen.findByText('4 matching')).not.toBeNull();
        expect(packageRequests()).toBe(1);

        // Switch to session B: A's suggestions are no longer displayed.
        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-2/methods');
        });
        expect(screen.queryByText('4 matching')).toBeNull();
        expect(screen.queryByTitle('com.demo.alpha')).toBeNull();

        // Opening the suggestions triggers a request for session B.
        fireEvent.click(getInput());
        expect(await screen.findByTitle('org.example')).not.toBeNull();
        expect(packageRequests()).toBe(2);
        expect(screen.queryByTitle('com.demo.alpha')).toBeNull();
    });

    it('cancels a pending request on session change and ignores its late response', async () => {
        let resolveA!: (response: Response) => void;
        const signalsA: Array<AbortSignal | null> = [];
        fetchMock.mockImplementation((input, init) => {
            const url = String(input);
            if (url.includes('/sess-1/')) {
                signalsA.push((init as RequestInit | undefined)?.signal ?? null);
                return new Promise<Response>((resolve) => {
                    resolveA = resolve;
                });
            }
            if (url.includes('/sess-2/')) {
                return Promise.resolve(jsonResponse({'org.example': 7}));
            }
            return Promise.resolve(jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500));
        });

        const {router} = renderInput();
        fireEvent.click(getInput());
        expect(packageRequests()).toBe(1);
        expect(screen.getByText('Loading packages…')).not.toBeNull();

        // Switch to session B while A's request is still pending.
        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-2/methods');
        });
        expect(signalsA[0]?.aborted).toBe(true);

        // A late response from A cannot overwrite B's packages.
        await act(async () => {
            resolveA(jsonResponse({'com.demo.alpha': 12}));
        });

        fireEvent.click(getInput());
        expect(await screen.findByTitle('org.example')).not.toBeNull();
        expect(screen.queryByTitle('com.demo.alpha')).toBeNull();
    });

    it('does not duplicate requests while a request is pending or loaded', async () => {
        let resolveA!: (response: Response) => void;
        fetchMock.mockImplementation((input) => {
            if (String(input).endsWith('/methods-packages')) {
                return new Promise<Response>((resolve) => {
                    resolveA = resolve;
                });
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });

        renderInput();
        fireEvent.click(getInput());
        fireEvent.click(getInput());
        fireEvent.change(getInput(), {target: {value: 'java'}});
        expect(packageRequests()).toBe(1);

        await act(async () => {
            resolveA(jsonResponse(DEFAULT_PACKAGE_COUNTS));
        });
        expect(await screen.findByText('2 matching')).not.toBeNull();

        // Reopening the popover after loading does not refetch either.
        fireEvent.keyDown(getInput(), {key: 'Escape'});
        fireEvent.click(getInput());
        expect(packageRequests()).toBe(1);
    });

    it('shows a failure state with retry when packages fail to load', async () => {
        fetchMock.mockImplementation(async (input) => {
            if (String(input).split('?')[0].endsWith('/methods-packages')) {
                return jsonResponse({code: 'INTERNAL_ERROR', message: 'packages exploded'}, 500);
            }
            return jsonResponse({code: 'INTERNAL_ERROR', message: 'unexpected endpoint'}, 500);
        });

        renderInput();
        fireEvent.click(getInput());
        expect(await screen.findByText('Failed to load packages.')).not.toBeNull();

        // Retry after the endpoint recovers.
        mockPackagesFetch();
        fireEvent.click(screen.getByText('Retry'));
        expect(await screen.findByText('4 matching')).not.toBeNull();
        expect(packageRequests()).toBe(2);
    });

    it('restarts package loading when returning to a session whose request was aborted', async () => {
        const requests: Array<{
            session: string;
            resolve: (response: Response) => void;
            signal: AbortSignal | null;
        }> = [];
        fetchMock.mockImplementation((input, init) => {
            const session = String(input).includes('/sess-2/') ? 'sess-2' : 'sess-1';
            return new Promise<Response>((resolve) => {
                requests.push({
                    session,
                    resolve,
                    signal: (init as RequestInit | undefined)?.signal ?? null,
                });
            });
        });

        const {router} = renderInput(); // session A (sess-1)

        // 1. Start loading packages for session A.
        fireEvent.click(getInput());
        expect(packageRequests()).toBe(1);
        expect(requests).toHaveLength(1);
        expect(requests[0].session).toBe('sess-1');

        // 2. Navigate to session B.
        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-2/methods');
        });

        // 3. Session A's request was aborted.
        expect(requests[0].signal?.aborted).toBe(true);

        // 4. Navigate back to session A.
        await act(async () => {
            await router.navigate('/workspaces/ws-1/sessions/sess-1/methods');
        });

        // 5-6. Clicking the filter input starts a new request for session A.
        fireEvent.click(getInput());
        expect(packageRequests()).toBe(2);
        expect(requests).toHaveLength(2);
        expect(requests[1].session).toBe('sess-1');

        // 7. Resolve the new request.
        await act(async () => {
            requests[1].resolve(jsonResponse(DEFAULT_PACKAGE_COUNTS));
        });

        // 8. Its package suggestions are displayed.
        expect(await screen.findByText('4 matching')).not.toBeNull();
        expect(screen.getByTitle('com.demo.alpha')).not.toBeNull();
    });
});
