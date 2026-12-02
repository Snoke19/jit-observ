import {API_BASE_URL, ApiError} from './client';
import {type Health, HealthSchema} from './types';

/**
 * Health and readiness probe. Unlike the other endpoints a degraded answer is
 * not an error body: the contract returns the Health object on 503 as well,
 * so both statuses resolve to the same shape.
 */
export async function getHealth(signal?: AbortSignal): Promise<Health> {
    const response = await fetch(`${API_BASE_URL}/api/health`, {signal}).catch(error => {
        signal?.throwIfAborted();
        throw new ApiError('INTERNAL_ERROR', error instanceof Error ? error.message : 'Network request failed', 0);
    });

    if (!response.ok && response.status !== 503) {
        throw new ApiError('INTERNAL_ERROR', `Request failed with status ${response.status}`, response.status);
    }

    let payload: unknown;
    try {
        payload = await response.json();
    } catch {
        signal?.throwIfAborted();
        throw new ApiError('INTERNAL_ERROR', 'Malformed response body', response.status);
    }

    const result = HealthSchema.safeParse(payload);
    if (!result.success) {
        throw new ApiError('INTERNAL_ERROR', 'Malformed response body', response.status);
    }
    return result.data;
}
