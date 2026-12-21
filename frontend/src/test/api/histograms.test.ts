import {afterEach, describe, expect, it, vi} from 'vitest';
import {getHistogram} from '@/lib/api/histograms.ts';

const POINTS = [
    {value: 0.001, count: 3},
    {value: 0.004, count: 1},
];

function stubFetch(body: unknown) {
    const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(body));
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('getHistogram', () => {
    it('reads compilation-time buckets from the compilation-times endpoint', async () => {
        const fetchMock = stubFetch(POINTS);

        await expect(getHistogram('ws-1', 'sess-1', 'compilation-times')).resolves.toEqual(POINTS);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/histogram/compilation-times',
            expect.anything(),
        );
    });

    it('reads bytecode-size buckets from the bytecode-size endpoint', async () => {
        const points = [{value: 24, count: 5}];
        const fetchMock = stubFetch(points);

        await expect(getHistogram('ws-1', 'sess-1', 'bytecode-size')).resolves.toEqual(points);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/histogram/bytecode-size',
            expect.anything(),
        );
    });

    it('reads native-code-size buckets from the nativecode-size endpoint', async () => {
        const points = [{value: 120, count: 2}];
        const fetchMock = stubFetch(points);

        await expect(getHistogram('ws-1', 'sess-1', 'nativecode-size')).resolves.toEqual(points);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/histogram/nativecode-size',
            expect.anything(),
        );
    });

    it('returns an empty array for a dataset with no eligible samples', async () => {
        const fetchMock = stubFetch([]);

        await expect(getHistogram('ws-1', 'sess-1', 'compilation-times')).resolves.toEqual([]);
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('passes an abort signal through to the request', async () => {
        const fetchMock = stubFetch([]);
        const controller = new AbortController();

        await getHistogram('ws-1', 'sess-1', 'bytecode-size', controller.signal);
        expect(fetchMock).toHaveBeenCalledWith(
            'http://localhost:8080/api/workspaces/ws-1/sessions/sess-1/histogram/bytecode-size',
            expect.objectContaining({signal: controller.signal}),
        );
    });

    it('rejects a point with a non-numeric value', async () => {
        stubFetch([{value: '120', count: 2}]);
        vi.spyOn(console, 'error').mockImplementation(() => {
        });

        await expect(getHistogram('ws-1', 'sess-1', 'nativecode-size'))
            .rejects.toMatchObject({name: 'ApiError', code: 'INTERNAL_ERROR', status: 200});
    });
});
