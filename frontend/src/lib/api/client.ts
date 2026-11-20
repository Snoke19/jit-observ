import {z} from 'zod';
import {ErrorBodySchema, type ErrorCode} from './types';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? (import.meta.env.DEV ? 'http://localhost:8080' : '');

export class ApiError extends Error {
    readonly code: ErrorCode;
    readonly status: number;

    constructor(code: ErrorCode, message: string, status: number) {
        super(message);
        this.name = 'ApiError';
        this.code = code;
        this.status = status;
    }
}

export type ApiFetchOptions = Omit<RequestInit, 'body'> & {
    body?: BodyInit | Record<string, unknown> | null;
};

const MessageSchema = z.object({message: z.string()});
export const NoContentSchema = z.undefined();

function isJsonObject(body: ApiFetchOptions['body']): body is Record<string, unknown> {
    return typeof body === 'object' && body !== null && Object.getPrototypeOf(body) === Object.prototype;
}

export async function apiFetch<S extends z.ZodType>(path: string, schema: S, options: ApiFetchOptions = {}): Promise<z.output<S>> {
    const {body, headers, ...init} = options;
    const wireHeaders = new Headers(headers);
    let wireBody: BodyInit | null | undefined;
    if (isJsonObject(body)) {
        wireBody = JSON.stringify(body);
        if (!wireHeaders.has('Content-Type')) wireHeaders.set('Content-Type', 'application/json');
    } else {
        wireBody = body;
    }

    let response: Response;
    try {
        response = await fetch(`${API_BASE_URL}${path}`, {...init, headers: wireHeaders, body: wireBody});
    } catch (error) {
        init.signal?.throwIfAborted();
        throw new ApiError('INTERNAL_ERROR', error instanceof Error ? error.message : 'Network request failed', 0);
    }

    const context = `[API] ${(init.method ?? 'GET').toUpperCase()} ${path.split(/[?#]/)[0]} (HTTP ${response.status})`;

    function logIssues(label: string, error: z.ZodError): void {
        if (!import.meta.env.DEV) return;
        console.error(`${context}: ${label}\n${z.prettifyError(error)}`);
    }

    if (!response.ok) {
        const payload: unknown = await response.json().catch(() => {
            init.signal?.throwIfAborted();
            return undefined;
        });

        const result = ErrorBodySchema.safeParse(payload);
        if (result.success) {
            const {code, message} = result.data;
            if (import.meta.env.DEV) console.error(`${context}: ${code}: ${message}`);
            throw new ApiError(code, message, response.status);
        }

        logIssues('Invalid API error body', result.error);
        const fallback = MessageSchema.safeParse(payload);
        if (fallback.success && import.meta.env.DEV) console.error(`${context}: ${fallback.data.message}`);

        throw new ApiError('INTERNAL_ERROR', fallback.success ? fallback.data.message : `Request failed with status ${response.status}`, response.status);
    }

    let payload: unknown = undefined;
    if (response.status !== 204) {
        try {
            payload = await response.json();
        } catch {
            init.signal?.throwIfAborted();
            if (import.meta.env.DEV) console.error(`${context}: Could not read the response as JSON`);
            throw new ApiError('INTERNAL_ERROR', 'Malformed response body', response.status);
        }
    }

    const result = schema.safeParse(payload);
    if (!result.success) {
        logIssues('Response validation failed', result.error);
        throw new ApiError('INTERNAL_ERROR', 'Malformed response body', response.status);
    }

    return result.data;
}
