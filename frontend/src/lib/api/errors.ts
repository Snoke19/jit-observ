import {ApiError} from './client';

export function formatApiRequestError(prefix: string, error: unknown): string {
    if (error instanceof ApiError) {
        // Status 0 is reserved by the client for transport/network failures;
        // reporting it as an HTTP response is misleading to users.
        return error.status === 0
            ? `${prefix}: Network request failed${error.message ? `: ${error.message}` : ''}`
            : `${prefix}: ${error.message} (HTTP ${error.status})`;
    }

    const message = error instanceof Error ? error.message : 'Unexpected error';
    return `${prefix}: ${message}`;
}
