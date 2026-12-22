import {describe, expect, it, vi} from 'vitest';
import {ApiError} from '@/lib/api/client.ts';
import {loadReportOrUnavailable, requireSessionParams} from '@/features/workbench/loaderUtils.ts';

describe('requireSessionParams', () => {
    it('returns valid params unchanged', () => {
        const result = requireSessionParams({workspaceId: 'ws-1', sessionId: 'sess-1'});
        expect(result).toEqual({workspaceId: 'ws-1', sessionId: 'sess-1'});
    });

    it('throws INVALID_REQUEST when workspaceId is missing', () => {
        expect(() => requireSessionParams({sessionId: 'sess-1'})).toThrowError(ApiError);
        expect(() => requireSessionParams({sessionId: 'sess-1'})).toThrowError(
            expect.objectContaining({
                code: 'INVALID_REQUEST',
                message: 'Missing workspace or session id.',
                status: 400,
            }),
        );
    });

    it('throws INVALID_REQUEST when sessionId is missing', () => {
        expect(() => requireSessionParams({workspaceId: 'ws-1'})).toThrowError(ApiError);
        expect(() => requireSessionParams({workspaceId: 'ws-1'})).toThrowError(
            expect.objectContaining({
                code: 'INVALID_REQUEST',
                message: 'Missing workspace or session id.',
                status: 400,
            }),
        );
    });

    it('throws INVALID_REQUEST when both are missing', () => {
        expect(() => requireSessionParams({})).toThrowError(ApiError);
    });
});

describe('loadReportOrUnavailable', () => {
    it('returns report result on success', async () => {
        const load = vi.fn().mockResolvedValue({data: 'test'});
        const result = await loadReportOrUnavailable(load);
        expect(result).toEqual({kind: 'report', report: {data: 'test'}});
        expect(load).toHaveBeenCalledTimes(1);
    });

    it('returns unavailable for REPORT_READ_FAILED ApiError', async () => {
        const load = vi.fn().mockRejectedValue(
            new ApiError('REPORT_READ_FAILED', 'report missing', 422),
        );
        const result = await loadReportOrUnavailable(load);
        expect(result).toEqual({kind: 'unavailable'});
    });

    it('rethrows other ApiError codes', async () => {
        const error = new ApiError('SESSION_NOT_FOUND', 'session missing', 404);
        const load = vi.fn().mockRejectedValue(error);
        await expect(loadReportOrUnavailable(load)).rejects.toBe(error);
    });

    it('rethrows non-ApiError errors', async () => {
        const error = new Error('network failure');
        const load = vi.fn().mockRejectedValue(error);
        await expect(loadReportOrUnavailable(load)).rejects.toBe(error);
    });

    it('rethrows string errors', async () => {
        const load = vi.fn().mockRejectedValue('some string error');
        await expect(loadReportOrUnavailable(load)).rejects.toBe('some string error');
    });
});
