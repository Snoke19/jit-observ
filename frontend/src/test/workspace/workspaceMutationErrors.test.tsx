import {act, cleanup, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import type {WorkspaceSummary} from '@/lib/api';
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

beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('workspace mutation errors', () => {
    it('rethrows a failed create without success updates or an error toast', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        const setWorkspaces = vi.fn();
        const toastAdd = vi.spyOn(toast, 'add');
        const {result} = renderHook(() =>
            useWorkspaceSubmissions({setWorkspaces}),
        );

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
        expect(setWorkspaces).not.toHaveBeenCalled();
        expect(toastAdd).not.toHaveBeenCalled();
    });

    it('rethrows a failed update without success updates or an error toast', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        const setWorkspaces = vi.fn();
        const toastAdd = vi.spyOn(toast, 'add');
        const {result} = renderHook(() =>
            useWorkspaceSubmissions({setWorkspaces}),
        );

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
        expect(setWorkspaces).not.toHaveBeenCalled();
        expect(toastAdd).not.toHaveBeenCalled();
    });

    it('rethrows a failed delete without success updates or an error toast', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('connection refused'));
        const setWorkspaces = vi.fn();
        const toastAdd = vi.spyOn(toast, 'add');
        const onDeleted = vi.fn();
        const onDeleteSuccess = vi.fn();
        const clearDialogWorkspace = vi.fn();
        const {result} = renderHook(() =>
            useDeleteWorkspace({
                setWorkspaces,
                onDeleted,
                onDeleteSuccess,
                clearDialogWorkspace,
            }),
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
        expect(setWorkspaces).not.toHaveBeenCalled();
        expect(toastAdd).not.toHaveBeenCalled();
        expect(onDeleted).not.toHaveBeenCalled();
        expect(onDeleteSuccess).not.toHaveBeenCalled();
        expect(clearDialogWorkspace).not.toHaveBeenCalled();
    });

    it('keeps a successful delete successful when onDeleted throws', async () => {
        fetchMock.mockResolvedValueOnce(new Response(null, {status: 204}));
        const workspace = seedWorkspace();
        const setWorkspaces = vi.fn();
        const toastAdd = vi.spyOn(toast, 'add');
        const onDeleted = vi.fn(() => {
            throw new Error('notification failed');
        });
        const {result} = renderHook(() =>
            useDeleteWorkspace({
                setWorkspaces,
                onDeleted,
                onDeleteSuccess: vi.fn(),
                clearDialogWorkspace: vi.fn(),
            }),
        );

        await act(async () => {
            await expect(result.current.handleDeleteConfirm(workspace)).resolves.eq('deleted');
        });

        expect(onDeleted).toHaveBeenCalledWith(workspace);
        expect(setWorkspaces).toHaveBeenCalledTimes(1);
        expect(toastAdd).toHaveBeenNthCalledWith(1, expect.objectContaining({type: 'success'}));
        expect(toastAdd).toHaveBeenNthCalledWith(2, expect.objectContaining({type: 'error'}));
    });

    it('keeps a successful delete successful when onDeleted rejects', async () => {
        fetchMock.mockResolvedValueOnce(new Response(null, {status: 204}));
        const workspace = seedWorkspace();
        const setWorkspaces = vi.fn();
        const toastAdd = vi.spyOn(toast, 'add');
        const onDeleted = vi.fn(() => Promise.reject(new Error('notification failed')));
        const {result} = renderHook(() =>
            useDeleteWorkspace({
                setWorkspaces,
                onDeleted,
                onDeleteSuccess: vi.fn(),
                clearDialogWorkspace: vi.fn(),
            }),
        );

        await act(async () => {
            await expect(result.current.handleDeleteConfirm(workspace)).resolves.eq('deleted');
        });

        expect(onDeleted).toHaveBeenCalledWith(workspace);
        expect(setWorkspaces).toHaveBeenCalledTimes(1);
        expect(toastAdd).toHaveBeenNthCalledWith(1, expect.objectContaining({type: 'success'}));
    });
});
