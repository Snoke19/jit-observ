import {getHistogram, type HistogramType} from '@/lib/api/histograms.ts';
import type {HistogramPoint} from '@/lib/api/types.ts';
import {createRouteLoader} from '@/features/workbench/loaderUtils.ts';

export const HISTOGRAM_ROUTE_ID = 'histogram';
export const DEFAULT_HISTOGRAM_TYPE: HistogramType = 'compilation-times';

export type HistogramLoaderData = {
    histogramType: HistogramType;
    data: HistogramPoint[];
};

/** Resolves the `type` search param; absent or unknown values fall back to the default. */
export function parseHistogramType(value: string | null): HistogramType {
    return value === 'bytecode-size' || value === 'nativecode-size' ? value : DEFAULT_HISTOGRAM_TYPE;
}

export const histogramLoader = createRouteLoader({
    requiredParams: ['workspaceId', 'sessionId'],
    missingParamsMessage: 'Missing workspace or session id.',
    fetchRouteData: async ({workspaceId, sessionId, request}): Promise<HistogramLoaderData> => {
        const histogramType = parseHistogramType(new URL(request.url).searchParams.get('type'));
        const data = await getHistogram(workspaceId, sessionId, histogramType, request.signal);
        return {histogramType, data};
    },
});
