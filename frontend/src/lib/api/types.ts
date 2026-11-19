export type WorkspaceSummary = {
    id: string;
    name: string;
    description: string | null;
    createdAt: string;
    sessionCount: number;
};

export type WorkspaceRequest = {
    /** Required. Trimmed server-side; must be non-blank, at most 128 chars. */
    name: string;
    /** Optional; stored verbatim, at most 1024 chars. May be omitted or null. */
    description?: string | null;
};

export type SessionState = 'PENDING' | 'RUNNING' | 'DONE' | 'FAILED';

export type SessionStatus = 'OK' | 'WARN' | 'ERROR';

export type Session = {
    id: string;
    /** Display name supplied at creation; null only for legacy rows. */
    name: string | null;
    workspaceId: string;
    state: SessionState;
    /** Null while PENDING/RUNNING; OK/WARN/ERROR after parse. */
    status: SessionStatus | null;
    /** Set when the session is created; never changes afterwards. */
    createdAt: string;
    /** Bytes of the last persisted report; null until one is persisted. */
    reportSize: number | null;
    /** True only when state == DONE. */
    done: boolean;
};

/**
 * Lightweight session summary from the workspace session list. It carries no
 * workspaceId/createdAt/report metadata, and there is no single-session GET:
 * full sessions are only returned by creation and upload. Name and status are
 * always present with real values.
 */
export type SessionSummary = {
    id: string;
    name: string;
    state: SessionState;
    status: SessionStatus;
};

/**
 * Body of the workspace session list: the workspace's name alongside its
 * session summaries. `workspaceName` is null only when the workspace is
 * unknown — the list endpoint answers 200 with an empty list, not 404, for
 * a workspace without sessions.
 */
export type SessionListResponse = {
    workspaceName: string | null;
    sessions: SessionSummary[];
};

/**
 * Parsing configuration for session creation: logFormat, projectDirectory, and jdkHome.
 * All three are required in the multipart request.
 */
export type SessionUploadConfig = {
    /** Log format key: hotspot, j9, graal. */
    logFormat: string;
    /** Base directory other relative config paths resolve against. */
    projectDirectory: string;
    /** JDK installation for source resolution; invalid values only warn. */
    jdkHome: string;
};

/** parser-info response: the persisted report wrapped with session metadata. */
export type SessionParseInfo = {
    sessionId: string;
    state: SessionState;
    status: SessionStatus | null;
    sessionName: string | null;
    parserInfo: ParserInfo;
};

/**
 * General information about the parsed log: log metadata, JVM metadata,
 * classpath overview, parsing diagnostics, log statistics and parser
 * environment. Raw header lines are never returned (they carry the
 * producer's JVM arguments, system properties and filesystem paths) — only
 * their counts.
 */
export type ParserInfo = {
    /** Parsed log filename; null when unknown. */
    logFile: string | null;
    /** Main class / launcher target recorded in the log header's command element; null when absent. */
    mainClass: string | null;
    /** Release text of the exact JVM build that produced the log; null when the header carries none. */
    vmVersion: string | null;
    /** Parser that produced this report ("JITWatch"), or "Unknown" on legacy reports. */
    parserName: string;
    /** Parser version ("1.7.0"), or "Unknown" on legacy reports. */
    parserVersion: string;
    /** Display name of the log format actually used, or "Unknown" on legacy reports. */
    logFormat: string;
    /** JDK major version (8, 11, 17, ...); 0 when the log carries none. */
    jdkMajorVersion: number;
    /** Log wall-clock start in epoch milliseconds; 0 when absent. */
    baseTimestamp: number;
    /** True when the log carries the JVM's end-of-complete-log marker; independent of hasParseError. */
    parseCompleted: boolean;
    headerLines: number;
    classLoaderLines: number;
    compilationLines: number;
    assemblyLines: number;
    /**
     * Total lines the parser classified into the four categories below
     * (their sum, supplied by the backend). Unclassified lines are not counted.
     */
    totalClassifiedLines: number;
    /**
     * Classpath locations derived from the log content itself — paths of the
     * machine that produced the log, not of the analysis server. Never
     * includes server-configured locations.
     */
    loggedClassLocations: string[];
    /**
     * Server-side class locations configured for this parse (request
     * classLocations plus discovered class-dump directories). Empty when none
     * were configured — which usually means application classes could not be
     * resolved (the session carries a warning), not a parse error.
     */
    configuredClassLocations: string[];
    /**
     * Server-side source locations configured for this parse, plus the JDK
     * src.zip when found. Empty when none were configured — source viewing is
     * opt-in and its absence is not a failure.
     */
    configuredSourceLocations: string[];
    /**
     * Warnings generated while resolving the parser configuration for this
     * parse. These describe the analysis configuration, not the parse, and are
     * kept separate from the parser diagnostics. A WARN session status always
     * has a matching entry here.
     */
    configurationWarnings: string[];
    /** Sorted fully-qualified names of every class registered in the parser model. */
    modelClasses: string[];
    /** True when the log did not parse cleanly; expect parseErrors entries. */
    hasParseError: boolean;
    hiddenClassWarningNeeded: boolean;
    /** Warning text when hiddenClassWarningNeeded; null when the parser does not expose the message. */
    hiddenClassWarning: string | null;
    /** Parse errors (severity ERROR); empty when clean. */
    parseErrors: string[];
    /** Non-fatal parser diagnostics (severity WARNING): resolution/analysis limitations, not parse errors. */
    parserWarnings: string[];
    /** Informational parser messages (severity INFO): normal progress entries. */
    parserMessages: string[];
};

export const Compiler = {
    C1: 'C1',
    C2: 'C2',
    UNKNOWN: 'UNKNOWN',
} as const;

export type Compiler = typeof Compiler[keyof typeof Compiler];

export const CompilationKind = {
    NORMAL: 'NORMAL',
    OSR: 'OSR',
    C2N: 'C2N',
    C2I: 'C2I',
    AOT: 'AOT',
    AOT_PRELOAD: 'AOT_PRELOAD',
    CONTINUATION_NATIVE: 'CONTINUATION_NATIVE',
    UNKNOWN: 'UNKNOWN',
} as const;

export type CompilationKind = typeof CompilationKind[keyof typeof CompilationKind];

export const Level = {
    LEVEL_0: 'LEVEL_0',
    LEVEL_1: 'LEVEL_1',
    LEVEL_2: 'LEVEL_2',
    LEVEL_3: 'LEVEL_3',
    LEVEL_4: 'LEVEL_4',
} as const;

export type Level = typeof Level[keyof typeof Level];

/**
 * Compiled-methods analysis of a persisted session report: aggregate
 * compilation statistics plus every method with at least one compilation record.
 */
export type CompiledMethodsReport = {
    /** Distinct methods with at least one emitted nmethod. */
    compiledMemberCount: number;
    /** Compilation attempts recorded for the listed methods. */
    compilationCount: number;
    /** Attempts that produced an nmethod. */
    emittedCount: number;
    /** Attempts whose completion record says success=false. */
    failedCount: number;
    c1Count: number;
    c2Count: number;
    /** Runtime stub compilations (compile_kind=c2n). */
    c2nCount: number;
    /** On-stack-replacement attempts (compile_kind=osr). */
    osrCount: number;
    /** Attempts with neither an nmethod nor a completion record. */
    unfinishedCount: number;
    /** Sum of known native sizes; unknown sizes are excluded, not zeroed. */
    nativeBytesKnown: number;
    /** Compilations without an nmsize record (truncated log or c2n stub). */
    unknownNativeSizeCount: number;
    methods: CompiledMethod[];
};

/**
 * One method reduced to its last compilation (the last entry in log order).
 */
export type CompiledMethod = {
    /** compile_id of the last compilation; null when the log carried none. */
    compileId: string | null;

    methodName: string;
    /** Declaring class name; null for metadata-only members. */
    signature: string | null;

    lastCompiler: Compiler;
    lastCompilationKind: CompilationKind;
    lastLevel: Level | null;

    iicount: number | null;
    nativeSize: number | null;

    totalCompiles: number;
    compilerCounts: Partial<Record<Compiler, number>>;

    queuedSeconds: number | null;
    compileStartSeconds: number | null;
    methodEmitSeconds: number | null;
};

export type HealthStatus = 'UP' | 'DOWN';

export type Health = {
    /** DOWN yields HTTP 503; UP also means ready to serve traffic. */
    status: HealthStatus;
    database: HealthStatus;
    storage: HealthStatus;
};

/** Frozen machine-readable error classification from the spec. */
export type ErrorCode =
    | 'WORKSPACE_NOT_FOUND'
    | 'SESSION_NOT_FOUND'
    | 'SESSION_NOT_PENDING'
    | 'INVALID_REQUEST'
    | 'PAYLOAD_TOO_LARGE'
    | 'INVALID_LOG'
    | 'REPORT_READ_FAILED'
    | 'STORAGE_ERROR'
    | 'WORKSPACE_NAME_CONFLICT'
    | 'INTERNAL_ERROR';

export type ErrorBody = {
    code: ErrorCode;
    message: string;
};
