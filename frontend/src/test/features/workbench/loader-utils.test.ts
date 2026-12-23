import {describe, expect, it, vi} from 'vitest';
import {ApiError} from '@/lib/api/client.ts';
import {createRouteLoader} from '@/features/workbench/loaderUtils.ts';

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

describe('createRouteLoader', () => {
    it('validates required params and injects them plus the request into the fetcher', async () => {
        const fetchRouteData = vi.fn().mockResolvedValue({ok: true});
        const loader = createRouteLoader({
            requiredParams: ['workspaceId', 'sessionId'],
            missingParamsMessage: 'Missing workspace or session id.',
            fetchRouteData,
        });
        const args = loaderArgs({workspaceId: 'ws-1', sessionId: 'sess-1', ignored: 'value'});

        const result = await loader(args);

        expect(result).toEqual({ok: true});
        expect(fetchRouteData).toHaveBeenCalledWith({
            workspaceId: 'ws-1',
            sessionId: 'sess-1',
            request: args.request,
        });
    });

    it('throws INVALID_REQUEST with the configured message when a required param is missing', async () => {
        const fetchRouteData = vi.fn();
        const loader = createRouteLoader({
            requiredParams: ['workspaceId', 'sessionId'],
            missingParamsMessage: 'Missing ids.',
            fetchRouteData,
        });

        await expect(loader(loaderArgs({workspaceId: 'ws-1'})))
            .rejects.toMatchObject({code: 'INVALID_REQUEST', message: 'Missing ids.', status: 400});
        expect(fetchRouteData).not.toHaveBeenCalled();
    });

    it('returns the configured unavailable result for REPORT_READ_FAILED ApiErrors', async () => {
        const loader = createRouteLoader({
            requiredParams: ['workspaceId'],
            missingParamsMessage: 'Missing workspace.',
            reportUnavailableResult: unavailable,
            fetchRouteData: vi.fn().mockRejectedValue(
                new ApiError('REPORT_READ_FAILED', 'report missing', 422),
            ),
        });

        await expect(loader(loaderArgs({workspaceId: 'ws-1'}))).resolves.toEqual(unavailable);
    });

    it('rethrows REPORT_READ_FAILED when no unavailable result is configured', async () => {
        const error = new ApiError('REPORT_READ_FAILED', 'report missing', 422);
        const loader = createRouteLoader({
            requiredParams: ['workspaceId'],
            missingParamsMessage: 'Missing workspace.',
            fetchRouteData: vi.fn().mockRejectedValue(error),
        });

        await expect(loader(loaderArgs({workspaceId: 'ws-1'}))).rejects.toBe(error);
    });

    it('rethrows non-REPORT_READ_FAILED ApiErrors unchanged', async () => {
        const error = new ApiError('SESSION_NOT_FOUND', 'session missing', 404);
        const loader = createRouteLoader({
            requiredParams: [],
            missingParamsMessage: 'Missing ids.',
            reportUnavailableResult: unavailable,
            fetchRouteData: vi.fn().mockRejectedValue(error),
        });

        await expect(loader(loaderArgs({}))).rejects.toBe(error);
    });

    it('rethrows other errors unchanged', async () => {
        const error = new Error('network failure');
        const loader = createRouteLoader({
            requiredParams: [],
            missingParamsMessage: 'Missing ids.',
            reportUnavailableResult: unavailable,
            fetchRouteData: vi.fn().mockRejectedValue(error),
        });

        await expect(loader(loaderArgs({}))).rejects.toBe(error);
    });

    it('rethrows non-ApiError rejections unchanged', async () => {
        const loader = createRouteLoader({
            requiredParams: [],
            missingParamsMessage: 'Missing ids.',
            reportUnavailableResult: unavailable,
            fetchRouteData: vi.fn().mockRejectedValue('some string error'),
        });

        await expect(loader(loaderArgs({}))).rejects.toBe('some string error');
    });
});
