import {ApiError, formatApiRequestError} from '@/lib/api';

type LoaderErrorView = {
    message: string;
    retryable: boolean;
};

export function classifyLoaderError(error: unknown, action: string): LoaderErrorView {
    if (error instanceof ApiError) {
        if (error.code === 'SESSION_NOT_FOUND') {
            return {message: 'Session not found.', retryable: false};
        }

        if (error.code === 'INVALID_REQUEST') {
            return {
                message: formatApiRequestError(`Failed to ${action}`, error),
                retryable: false,
            };
        }
    }

    return {message: formatApiRequestError(`Failed to ${action}`, error), retryable: true};
}
