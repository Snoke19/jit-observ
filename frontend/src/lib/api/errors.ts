import {ApiError} from './client';

export function formatApiErrorDetail(error: unknown): string {
    if (!(error instanceof ApiError)) return error instanceof Error ? error.message : 'Unexpected error';
    if (error.status !== 0) return `${error.message} (HTTP ${error.status})`;
    return error.message && error.message !== 'Network request failed'
        ? `Network request failed: ${error.message}`
        : 'Network request failed';
}

export function formatApiRequestError(prefix: string, error: unknown): string {
    return `${prefix}: ${formatApiErrorDetail(error)}`;
}
