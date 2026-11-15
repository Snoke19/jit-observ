import {ApiError} from './client';

export function formatApiErrorDetail(error: unknown): string {
    if (error instanceof ApiError) {
        return error.status === 0
            ? `Network request failed${error.message ? `: ${error.message}` : ''}`
            : `${error.message} (HTTP ${error.status})`;
    }

    return error instanceof Error ? error.message : 'Unexpected error';
}

export function formatApiRequestError(prefix: string, error: unknown): string {
    return `${prefix}: ${formatApiErrorDetail(error)}`;
}
