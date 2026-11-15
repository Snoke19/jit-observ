import {act, cleanup, renderHook} from '@testing-library/react';
import {createMemoryRouter, RouterProvider} from 'react-router';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {ReactNode} from 'react';
import type {WorkspaceSummary} from '@/lib/api/types.ts';
import {toast} from '@/components/ui/toast.tsx';
import {useWorkspaceSubmissions} from '@/features/workspaces/hooks/useWorkspaceSubmissions.ts';
import {useDeleteWorkspace} from '@/features/workspaces/hooks/useDeleteWorkspace.ts';

const fetchMock = vi.fn();

function seedWorkspace(): WorkspaceSummary {
    return {
        id: 'ws-1',
        name: 'alpha',
        description: 'first workspace',
        createdAt: '2026-10-06T10:00:00Z',
        sessionCount: 2,
    };
}

// The hooks use the router's revalidator, so they render inside a data router.
function setupHook<T>(hook: () => T) {
    const wrapper = ({children}: { children: ReactNode }) => {
        const router = createMemoryRouter([{path: '*', Component: () => children}],
            {initialEntries: ['/x']});
        return <RouterProvider router={router}/>;
    };
    return renderHook(hook, {wrapper});
}

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('workspace mutation errors', () => {
    it('rethrows a failed create without a success toast', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        const toastAdd = vi.spyOn(toast, 'add');
        const {result} = setupHook(() => useWorkspaceSubmissions());

        let failure: unknown;
        await act(async () => {
            try {
                await result.current.handleDialogSubmit(null, {
                    name: 'alpha',
                    description: '',
                });
            } catch (error) {
                failure = error;
            }
        });

        expect(failure).toBeInstanceOf(Error);
        expect(toastAdd).not.toHaveBeenCalled();
    });

    it('rethrows a failed update without a success toast', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        const toastAdd = vi.spyOn(toast, 'add');
        const {result} = setupHook(() => useWorkspaceSubmissions());

        let failure: unknown;
        await act(async () => {
            try {
                await result.current.handleDialogSubmit('ws-1', {
                    name: 'alpha',
                    description: '',
                });
            } catch (error) {
                failure = error;
            }
        });

        expect(failure).toBeInstanceOf(Error);
        expect(toastAdd).not.toHaveBeenCalled();
    });

    it('rethrows a failed delete without success side effects', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        const toastAdd = vi.spyOn(toast, 'add');
        const onDeleteSuccess = vi.fn();
        const clearDialogWorkspace = vi.fn();
        const {result} = setupHook(() =>
            useDeleteWorkspace({onDeleteSuccess, clearDialogWorkspace}),
        );

        let failure: unknown;
        await act(async () => {
            try {
                await result.current.handleDeleteConfirm(seedWorkspace());
            } catch (error) {
                failure = error;
            }
        });

        expect(failure).toBeInstanceOf(Error);
        expect(toastAdd).not.toHaveBeenCalled();
        expect(onDeleteSuccess).not.toHaveBeenCalled();
        expect(clearDialogWorkspace).not.toHaveBeenCalled();
    });

    it('a successful delete clears the dialog and reports success', async () => {
        fetchMock.mockResolvedValueOnce(new Response(null, {status: 204}));
        const workspace = seedWorkspace();
        const toastAdd = vi.spyOn(toast, 'add');
        const onDeleteSuccess = vi.fn();
        const clearDialogWorkspace = vi.fn();
        const {result} = setupHook(() =>
            useDeleteWorkspace({onDeleteSuccess, clearDialogWorkspace}),
        );

        await act(async () => {
            await expect(result.current.handleDeleteConfirm(workspace)).resolves.eq('deleted');
        });

        expect(toastAdd).toHaveBeenCalledWith(expect.objectContaining({type: 'success'}));
        expect(onDeleteSuccess).toHaveBeenCalledWith(workspace.id);
        expect(clearDialogWorkspace).toHaveBeenCalledWith(workspace.id);
    });
});
