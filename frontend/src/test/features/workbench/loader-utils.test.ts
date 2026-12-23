import {describe, expect, it, vi} from 'vitest';
import {ApiError} from '@/lib/api/client.ts';
import {createSessionLoader} from '@/features/workbench/loaderUtils.ts';

function loaderArgs(params: Record<string, string | undefined>) {
    const request = new Request('http://localhost/example');
    return {
        params,
        request,
        url: new URL(request.url),
        pattern: '/example',
        context: undefined,
    };
}

const unavailable = {kind: 'unavailable'} as const;

describe('createSessionLoader', () => {
    it('validates session params and injects them plus the request into the handler', async () => {
        const handler = vi.fn().mockResolvedValue({ok: true});
        const loader = createSessionLoader(handler);
        const args = loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1', ignored: 'value'});

        const result = await loader(args);

        expect(result).toEqual({ok: true});
        expect(handler).toHaveBeenCalledWith({
            workspaceId: 'ws-1',
            sessionId: 'sess-1',
            request: args.request,
        });
    });

    it('throws INVALID_REQUEST when a session param is missing', async () => {
        const handler = vi.fn();
        const loader = createSessionLoader(handler);

        await expect(loader(loaderArgs({workspaceId: 'ws-1'})))
            .rejects.toMatchObject({
                code: 'INVALID_REQUEST',
                message: 'Missing workspace or session id.',
                status: 400,
            });
        expect(handler).not.toHaveBeenCalled();
    });

    it('returns the configured unavailable result for REPORT_READ_FAILED ApiErrors', async () => {
        const loader = createSessionLoader(
            vi.fn().mockRejectedValue(new ApiError('REPORT_READ_FAILED', 'report missing', 422)),
            {reportUnavailableResult: unavailable},
        );

        await expect(loader(loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1'})))
            .resolves.toEqual(unavailable);
    });

    it('rethrows REPORT_READ_FAILED when no unavailable result is configured', async () => {
        const error = new ApiError('REPORT_READ_FAILED', 'report missing', 422);
        const loader = createSessionLoader(vi.fn().mockRejectedValue(error));

        await expect(loader(loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1'})))
            .rejects.toBe(error);
    });

    it('rethrows non-REPORT_READ_FAILED ApiErrors unchanged', async () => {
        const error = new ApiError('SESSION_NOT_FOUND', 'session missing', 404);
        const loader = createSessionLoader(
            vi.fn().mockRejectedValue(error),
            {reportUnavailableResult: unavailable},
        );

        await expect(loader(loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1'})))
            .rejects.toBe(error);
    });

    it('rethrows other errors unchanged', async () => {
        const error = new Error('network failure');
        const loader = createSessionLoader(
            vi.fn().mockRejectedValue(error),
            {reportUnavailableResult: unavailable},
        );

        await expect(loader(loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1'})))
            .rejects.toBe(error);
    });

    it('rethrows non-ApiError rejections unchanged', async () => {
        const loader = createSessionLoader(
            vi.fn().mockRejectedValue('some string error'),
            {reportUnavailableResult: unavailable},
        );

        await expect(loader(loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1'})))
            .rejects.toBe('some string error');
    });
});
