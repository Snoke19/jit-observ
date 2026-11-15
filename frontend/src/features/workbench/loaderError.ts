import {ApiError} from "@/lib/api/client.ts";
import {formatApiErrorDetail} from "@/lib/api/errors.ts";

type LoaderErrorView = {
    title: string;
    description: string;
    retryable: boolean;
};

export function classifyLoaderError(error: unknown, action: string): LoaderErrorView {
    if (error instanceof ApiError && error.code === 'SESSION_NOT_FOUND') {
        return {
            title: 'Session not found.',
            description: 'This URL does not match an existing session — it may have been deleted or belongs to another workspace.',
            retryable: false,
        };
    }

    const retryable = !(error instanceof ApiError && error.code === 'INVALID_REQUEST');

    return {
        title: `Failed to ${action}`,
        description: formatApiErrorDetail(error),
        retryable,
    };
}
