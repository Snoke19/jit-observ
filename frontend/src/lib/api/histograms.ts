import {apiFetch} from './client.ts';
import {type HistogramPoint, HistogramPointArraySchema} from './types.ts';

export type HistogramType = 'compilation-times' | 'bytecode-size' | 'nativecode-size';

export function getHistogram(workspaceId: string,
                             sessionId: string,
                             histogramType: HistogramType,
                             signal?: AbortSignal): Promise<HistogramPoint[]> {
    const path = `/api/workspaces/${encodeURIComponent(workspaceId)}/sessions/${encodeURIComponent(sessionId)}/histogram/${histogramType}`;
    return apiFetch(path, HistogramPointArraySchema, {signal});
}
