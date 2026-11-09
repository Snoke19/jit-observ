import {apiFetch, isHealth} from './client';
import type {Health} from './types';

/**
 * Health and readiness probe. Resolves with the Health body on 200; a 503
 * DOWN answer throws ApiError with status 503 (the Health body itself is not
 * exposed through the error).
 */
export function getHealth(signal?: AbortSignal): Promise<Health> {
    return apiFetch<Health>('/api/health', {signal, validate: isHealth});
}
