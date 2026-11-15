import type {
    CompiledMethodsReport,
    ErrorBody,
    ErrorCode,
    ParserInfo,
    SessionListResponse,
    SessionParseInfo,
    SessionState,
    SessionStatus,
} from './types';

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080';

/**
 * API failure. Classify by `code` (frozen contract), never by `message`.
 * `status` is the HTTP status; `code` is `INTERNAL_ERROR` when the body
 * is not a spec `{ code, message }` error (network failure, HTML page, …).
 */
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

/** Frozen set of spec-defined error codes, used to narrow server input. */
const KNOWN_ERROR_CODES: ReadonlySet<string> = new Set<ErrorCode>([
    'WORKSPACE_NOT_FOUND',
    'SESSION_NOT_FOUND',
    'SESSION_NOT_PENDING',
    'INVALID_REQUEST',
    'PAYLOAD_TOO_LARGE',
    'INVALID_LOG',
    'REPORT_READ_FAILED',
    'STORAGE_ERROR',
    'WORKSPACE_NAME_CONFLICT',
    'INTERNAL_ERROR',
]);

function isPlainObject(value: unknown): value is Record<string, unknown> {
    return (
        typeof value === 'object' &&
        value !== null &&
        Object.getPrototypeOf(value) === Object.prototype
    );
}

function isErrorBody(value: unknown): value is ErrorBody {
    return (
        isPlainObject(value) &&
        typeof value.code === 'string' &&
        typeof value.message === 'string' &&
        KNOWN_ERROR_CODES.has(value.code as string)
    );
}

/**
 * Optional runtime shape validator passed by per-endpoint wrappers.
 * Returning `false` causes apiFetch to throw an INTERNAL_ERROR ApiError
 * ("Malformed response body") with status from the response.
 * When omitted, any successfully-parsed JSON value is accepted as T.
 *
 * Validators intentionally check only structural invariants that would
 * crash the UI if violated (e.g. array endpoints that get mapped over,
 * required id/name/state fields the UI dereferences). They do not attempt
 * to exhaustively verify every field against the TypeScript type.
 */
export type ResponseValidator = (value: unknown) => boolean;

export type ApiFetchOptions = Omit<RequestInit, 'body'> & {
    body?: BodyInit | Record<string, unknown> | null;
    /** Optional runtime shape validator for the success body. */
    validate?: ResponseValidator;
};

/**
 * Thin wrapper over `fetch` against the API base URL.
 * - Plain-object `body` is serialized as JSON; FormData/Blob/primitives pass through.
 * - Non-2xx responses throw `ApiError` parsed from the spec `{code,message}` body.
 *   Unknown codes or malformed/non-JSON error bodies fall back to INTERNAL_ERROR.
 * - `204 No Content` resolves `undefined` (use `apiFetch<void>`).
 * - Malformed JSON (success or error) is normalized to ApiError rather than
 *   leaking a SyntaxError to callers.
 * - When `validate` is provided, non-matching success bodies become ApiError.
 */
export async function apiFetch<T>(
    path: string,
    options: ApiFetchOptions = {},
): Promise<T> {
    const {body, headers, validate, ...init} = options;

    let wireBody: BodyInit | null | undefined;
    const wireHeaders = new Headers(headers);
    if (body !== undefined && body !== null && !(body instanceof FormData)) {
        if (isPlainObject(body)) {
            wireBody = JSON.stringify(body);
            if (!wireHeaders.has('Content-Type')) {
                wireHeaders.set('Content-Type', 'application/json');
            }
        } else {
            wireBody = body as BodyInit;
        }
    } else {
        wireBody = body as BodyInit | null | undefined;
    }

    let response: Response;
    try {
        response = await fetch(`${API_BASE_URL}${path}`, {
            ...init,
            headers: wireHeaders,
            body: wireBody,
        });
    } catch (error) {
        throw new ApiError(
            'INTERNAL_ERROR',
            error instanceof Error ? error.message : 'Network request failed',
            0,
        );
    }

    if (response.status === 204) {
        return undefined as T;
    }

    if (!response.ok) {
        let code: ErrorCode = 'INTERNAL_ERROR';
        let message = `Request failed with status ${response.status}`;
        try {
            const payload: unknown = await response.json();
            if (isErrorBody(payload)) {
                code = payload.code;
                message = payload.message;
            } else if (
                isPlainObject(payload) &&
                typeof (payload as { message?: unknown }).message === 'string'
            ) {
                // Preserve a server-supplied message even when the code is
                // unknown/malformed, but keep the code as INTERNAL_ERROR so
                // callers' `switch (error.code)` stays exhaustive.
                message = (payload as { message: string }).message;
            }
        } catch {
            // Non-JSON or malformed error body: keep the fallback above.
        }
        throw new ApiError(code, message, response.status);
    }

    let data: unknown;
    try {
        data = await response.json();
    } catch {
        throw new ApiError(
            'INTERNAL_ERROR',
            'Malformed response body',
            response.status,
        );
    }

    if (validate && !validate(data)) {
        throw new ApiError(
            'INTERNAL_ERROR',
            'Malformed response body',
            response.status,
        );
    }

    return data as T;
}

/*
 * Lightweight runtime validators for per-endpoint response shapes.
 * We only validate the structural invariants that would otherwise
 * crash renderers or routing logic if violated (e.g. array endpoints
 * that the UI maps over, object endpoints whose required fields are
 * dereferenced immediately). Field-level type checks (string/number)
 * are intentionally omitted — they are TypeScript's responsibility
 * against a trusted backend — except where required by the UI.
 */
function isRecord(value: unknown): value is Record<string, unknown> {
    return isPlainObject(value);
}

function hasString(value: Record<string, unknown>, key: string): boolean {
    return typeof value[key] === 'string';
}

function hasStringArray(value: Record<string, unknown>, key: string): boolean {
    return Array.isArray(value[key]) && (value[key] as unknown[]).every((item) => typeof item === 'string');
}

function hasNumber(value: Record<string, unknown>, key: string): boolean {
    return typeof value[key] === 'number';
}

function hasNumberOrNull(value: Record<string, unknown>, key: string): boolean {
    return value[key] === null || typeof value[key] === 'number';
}

function hasStringOrNull(value: Record<string, unknown>, key: string): boolean {
    return value[key] === null || typeof value[key] === 'string';
}

function hasBoolean(value: Record<string, unknown>, key: string): boolean {
    return typeof value[key] === 'boolean';
}

export function isWorkspaceSummaryArray(value: unknown): value is Array<{ id: string; name: string }> {
    return (
        Array.isArray(value) &&
        value.every(
            (item): item is { id: string; name: string } =>
                isRecord(item) && hasString(item, 'id') && hasString(item, 'name'),
        )
    );
}

export function isWorkspace(value: unknown): value is { id: string; name: string } {
    return isRecord(value) && hasString(value, 'id') && hasString(value, 'name');
}

export function isSession(value: unknown): value is { id: string; name: string | null; state: string } {
    return (
        isRecord(value) &&
        hasString(value, 'id') &&
        (hasString(value, 'name') || value.name === null) &&
        hasString(value, 'state')
    );
}

export function isSessionListResponse(value: unknown): value is SessionListResponse {
    return (
        isRecord(value) &&
        (hasString(value, 'workspaceName') || value.workspaceName === null) &&
        Array.isArray(value.sessions) &&
        value.sessions.every(isSession)
    );
}

export function isHealth(value: unknown): value is Record<string, string> {
    return (
        isRecord(value) &&
        hasString(value, 'status') &&
        hasString(value, 'database') &&
        hasString(value, 'storage')
    );
}

/**
 * parser-info structure the UI dereferences directly: every list ParserReport
 * maps over or reads `.length` on, the booleans that select rendered variants
 * (ParserHealth indexes a config record with `parseCompleted`), the line
 * counters fed into the number/percent formatters, and the metadata strings
 * rendered verbatim. Nullable fields must at least be the right type or null.
 */
function isParserInfoStructure(value: unknown): value is ParserInfo {
    return (
        isRecord(value) &&
        hasStringOrNull(value, 'logFile') &&
        hasStringOrNull(value, 'mainClass') &&
        hasStringOrNull(value, 'vmVersion') &&
        hasString(value, 'parserName') &&
        hasString(value, 'parserVersion') &&
        hasString(value, 'logFormat') &&
        hasNumber(value, 'jdkMajorVersion') &&
        hasNumber(value, 'baseTimestamp') &&
        hasBoolean(value, 'parseCompleted') &&
        hasBoolean(value, 'hasParseError') &&
        hasBoolean(value, 'hiddenClassWarningNeeded') &&
        hasStringOrNull(value, 'hiddenClassWarning') &&
        hasNumber(value, 'headerLines') &&
        hasNumber(value, 'classLoaderLines') &&
        hasNumber(value, 'compilationLines') &&
        hasNumber(value, 'assemblyLines') &&
        hasNumber(value, 'totalClassifiedLines') &&
        hasStringArray(value, 'parseErrors') &&
        hasStringArray(value, 'parserWarnings') &&
        hasStringArray(value, 'parserMessages') &&
        hasStringArray(value, 'configurationWarnings') &&
        hasStringArray(value, 'modelClasses') &&
        hasStringArray(value, 'loggedClassLocations') &&
        hasStringArray(value, 'configuredClassLocations') &&
        hasStringArray(value, 'configuredSourceLocations')
    );
}

function isSessionState(value: unknown): value is SessionState {
    return value === 'PENDING' || value === 'RUNNING' || value === 'DONE' || value === 'FAILED';
}

function isSessionStatusOrNull(value: unknown): value is SessionStatus | null {
    return value === null || value === 'OK' || value === 'WARN' || value === 'ERROR';
}

export function isSessionParseInfo(value: unknown): value is SessionParseInfo {
    return (
        isRecord(value) &&
        hasString(value, 'sessionId') &&
        hasStringOrNull(value, 'sessionName') &&
        isSessionState(value.state) &&
        isSessionStatusOrNull(value.status) &&
        isParserInfoStructure(value.parserInfo)
    );
}

/**
 * Lifecycle events consumed by method-summary's status derivation: the
 * invalidation counter and the deopt-reason list it reads `.length` on.
 * trapReasons and the timing fields are not read by the frontend and stay
 * trusted to the TypeScript types.
 */
function isLifecycleViewStructure(value: unknown): boolean {
    return (
        isRecord(value) &&
        hasNumber(value, 'invalidationCount') &&
        hasStringArray(value, 'deoptReasons')
    );
}

/**
 * One compilation attempt as consumed by method-summary / MethodsTable:
 * the flags that derive compiler and status, the timestamps that pick the
 * latest attempt/emission, and the nullable fields rendered as "Unknown"/"—".
 * Attempt bookkeeping fields not read by the frontend stay trusted.
 */
function isCompilationEntryStructure(value: unknown): boolean {
    return (
        isRecord(value) &&
        hasString(value, 'compileId') &&
        hasStringOrNull(value, 'compiler') &&
        hasNumberOrNull(value, 'level') &&
        hasNumberOrNull(value, 'queuedSeconds') &&
        hasNumberOrNull(value, 'startSeconds') &&
        hasNumberOrNull(value, 'emitSeconds') &&
        hasNumberOrNull(value, 'nativeSize') &&
        hasBoolean(value, 'emitted') &&
        hasBoolean(value, 'failed') &&
        hasBoolean(value, 'unfinished') &&
        hasBoolean(value, 'osr') &&
        hasBoolean(value, 'c2n') &&
        isLifecycleViewStructure(value.lifecycle)
    );
}

/**
 * One method as consumed by method-summary / MethodsTable / signatures:
 * identity fields rendered and keyed, the counters shown per row, and the
 * compilations list driving the whole summary derivation.
 */
function isCompiledMethodStructure(value: unknown): boolean {
    return (
        isRecord(value) &&
        hasString(value, 'memberSignature') &&
        hasString(value, 'memberName') &&
        hasStringOrNull(value, 'classSignature') &&
        (value.paramTypeNames === null || hasStringArray(value, 'paramTypeNames')) &&
        hasBoolean(value, 'constructor') &&
        hasNumber(value, 'compilationCount') &&
        hasNumber(value, 'emittedCount') &&
        hasNumberOrNull(value, 'lastEmitSeconds') &&
        Array.isArray(value.compilations) &&
        value.compilations.every(isCompilationEntryStructure)
    );
}

/**
 * Methods report structure actually consumed by the frontend: the counters
 * MethodsStats renders, the warnings list MethodsSection maps over, and every
 * method with its compilation entries. Report bookkeeping the UI never reads
 * (modelClassCount, memberCount, lifecycleSummary, summary, …) stays trusted.
 */
export function isCompiledMethodsReport(value: unknown): value is CompiledMethodsReport {
    return (
        isRecord(value) &&
        hasNumber(value, 'compiledMemberCount') &&
        hasNumber(value, 'compilationCount') &&
        hasNumber(value, 'emittedCount') &&
        hasNumber(value, 'failedCount') &&
        hasNumber(value, 'unfinishedCount') &&
        hasNumber(value, 'c1Count') &&
        hasNumber(value, 'c2Count') &&
        hasNumber(value, 'c2nCount') &&
        hasNumber(value, 'osrCount') &&
        hasNumber(value, 'nativeBytesKnown') &&
        hasNumber(value, 'unknownNativeSizeCount') &&
        hasStringArray(value, 'warnings') &&
        Array.isArray(value.methods) &&
        value.methods.every(isCompiledMethodStructure)
    );
}
