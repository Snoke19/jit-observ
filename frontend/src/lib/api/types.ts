import {z} from "zod";
import {CompilationTimelineEventType} from "@/lib/api/types/compilationTimelineEventType.ts";
import {Compiler} from "@/lib/api/types/compiler.ts";
import {CompilationKind} from "@/lib/api/types/compilationKind.ts";
import {LogFormat} from "@/lib/api/types/logFormat.ts";
import {Level} from "@/lib/api/types/level.ts";

const text = z.string();
const num = z.number();
const flag = z.boolean();
const strings = z.array(text);

export const CompilerSchema = z.enum(Compiler);
export const CompilationKindSchema = z.enum(CompilationKind);
export const LevelSchema = z.enum(Level);
export const LogFormatSchema = z.enum(LogFormat);

export const SessionStateSchema = z.enum(["PENDING", "RUNNING", "DONE", "FAILED"]);
export type SessionState = z.infer<typeof SessionStateSchema>;

export const SessionStatusSchema = z.enum(["OK", "WARN", "ERROR"]);
export type SessionStatus = z.infer<typeof SessionStatusSchema>;

export const ErrorCodeSchema = z.enum(["WORKSPACE_NOT_FOUND", "SESSION_NOT_FOUND", "SESSION_NOT_PENDING", "METHOD_NOT_FOUND", "INVALID_REQUEST", "PAYLOAD_TOO_LARGE", "INVALID_LOG", "REPORT_READ_FAILED", "STORAGE_ERROR", "WORKSPACE_NAME_CONFLICT", "INTERNAL_ERROR"]);
export type ErrorCode = z.infer<typeof ErrorCodeSchema>;

export const WorkspaceSummarySchema = z.object({
    id: text,
    name: text,
    createdAt: text,
    description: text.nullable(),
    sessionCount: num,
});
export type WorkspaceSummary = z.infer<typeof WorkspaceSummarySchema>;

export const WorkspaceSummaryArraySchema = z.array(WorkspaceSummarySchema);

export const WorkspaceRequestSchema = z.object({
    name: text.trim().min(1).max(128),
    description: text.max(1024).nullable().optional(),
});
export type WorkspaceRequest = z.infer<typeof WorkspaceRequestSchema>;

export const SessionSchema = z.object({
    id: text,
    workspaceId: text,
    createdAt: text,
    name: text.nullable(),
    state: SessionStateSchema,
    status: SessionStatusSchema.nullable(),
    reportSize: num.nullable(),
    done: flag,
});
export type Session = z.infer<typeof SessionSchema>;

export const SessionSummarySchema = z.object({
    id: text,
    name: text.nullable(),
    state: SessionStateSchema,
    status: SessionStatusSchema.nullable(),
});
export type SessionSummary = z.infer<typeof SessionSummarySchema>;

export const SessionListResponseSchema = z.object({
    workspaceName: text.nullable(),
    sessions: SessionSummarySchema.array(),
});
export type SessionListResponse = z.infer<typeof SessionListResponseSchema>;

export const SessionUploadConfigSchema = z.object({
    logFormat: LogFormatSchema,
    projectDirectory: text.trim().min(1),
    jdkHome: text.trim().min(1),
});
export type SessionUploadConfig = z.infer<typeof SessionUploadConfigSchema>;

export const ParserInfoSchema = z.object({
    logFile: text.nullable(),
    mainClass: text.nullable(),
    vmVersion: text.nullable(),
    hiddenClassWarning: text.nullable(),
    parserName: text,
    parserVersion: text,
    logFormat: text,
    jdkMajorVersion: num,
    baseTimestamp: num,
    headerLines: num,
    classLoaderLines: num,
    compilationLines: num,
    assemblyLines: num,
    totalClassifiedLines: num,
    parseCompleted: flag,
    hasParseError: flag,
    hiddenClassWarningNeeded: flag,
    loggedClassLocations: strings,
    configuredClassLocations: strings,
    configuredSourceLocations: strings,
    configurationWarnings: strings,
    modelClasses: strings,
    parseErrors: strings,
    parserWarnings: strings,
    parserMessages: strings,
});
export type ParserInfo = z.infer<typeof ParserInfoSchema>;

export const SessionParseInfoSchema = z.object({
    sessionId: text,
    sessionName: text.nullable(),
    state: SessionStateSchema,
    status: SessionStatusSchema.nullable(),
    parserInfo: ParserInfoSchema,
});
export type SessionParseInfo = z.infer<typeof SessionParseInfoSchema>;

export const CompilerCompilationCountSchema = z.object({
    compiler: CompilerSchema.nullable(),
    compilationKind: CompilationKindSchema.nullable(),
});
export type CompilerCompilationCount = z.infer<typeof CompilerCompilationCountSchema>;

export const CompiledMethodSchema = z.object({
    methodId: text,
    compileId: text.nullable(),
    signature: text.nullable(),
    methodName: text,
    returnTypeName: text.nullable(),
    paramTypeNames: text.array().nullable(),
    lastCompiler: CompilerSchema.nullable(),
    lastCompilationKind: CompilationKindSchema.nullable(),
    lastLevel: LevelSchema.nullable(),
    iicount: num.nullable(),
    nativeSize: num.nullable(),
    queuedMillis: num.nullable(),
    compileStartMillis: num.nullable(),
    methodEmitMillis: num.nullable(),
    totalCompiles: num,
    compilerCounts: CompilerCompilationCountSchema.array(),
});
export type CompiledMethod = z.infer<typeof CompiledMethodSchema>;

export const CompiledMethodsReportSchema = z.object({
    methods: CompiledMethodSchema.array(),
});
export type CompiledMethodsReport = z.infer<typeof CompiledMethodsReportSchema>;

export const CompiledMethodsStatisticsSchema = z.object({
    compiledMemberCount: num,
    compilationCount: num,
    emittedCount: num,
    failedCount: num,
    staleCount: num,
    compilersCount: z.partialRecord(CompilerSchema, num),
    compilationKindsCount: z.partialRecord(CompilationKindSchema, num),
    levelsCount: z.partialRecord(LevelSchema, num),
    nativeBytesKnown: num,
});
export type CompiledMethodsStatistics = z.infer<typeof CompiledMethodsStatisticsSchema>;

export const PaginationMetaSchema = z.object({
    limit: num.int().min(1).max(500),
    offset: num.int().nonnegative(),
    total: num.int().nonnegative(),
    totalPages: num.int().nonnegative(),
    hasNext: flag,
    hasPrevious: flag,
});
export type PaginationMeta = z.infer<typeof PaginationMetaSchema>;

export const PagedCompiledMethodsReportSchema = z.object({
    data: CompiledMethodsReportSchema,
    pagination: PaginationMetaSchema,
});
export type PagedCompiledMethodsReport = z.infer<typeof PagedCompiledMethodsReportSchema>;

export const MethodOptionSchema = z.object({
    methodId: text,
    methodName: text,
    signature: text.nullable(),
    returnTypeName: text.nullable(),
    paramTypeNames: strings.nullable(),
});
export type MethodOption = z.infer<typeof MethodOptionSchema>;
export const PagedMethodOptionsSchema = z.object({
    data: MethodOptionSchema.array(),
    pagination: PaginationMetaSchema,
});
export type PagedMethodOptions = z.infer<typeof PagedMethodOptionsSchema>;

export const CompilationTimelineMethodRefSchema = z.object({
    methodId: text,
    methodName: text.nullable(),
    signature: text.nullable(),
    returnTypeName: text.nullable(),
    paramTypeNames: text.array().nullable()
});
export type CompilationTimelineMethodRef = z.infer<typeof CompilationTimelineMethodRefSchema>;

export const CompilationTimelineEventTypeSchema = z.enum(Object.values(CompilationTimelineEventType));

export const CompilationTimelineEventSchema = z.object({
    type: CompilationTimelineEventTypeSchema,
    timestampMillis: num.nullable(),
    compileId: text.nullable(),
    method: CompilationTimelineMethodRefSchema.nullable(),
    compiler: CompilerSchema.nullable(),
    compilationKind: CompilationKindSchema.nullable(),
    level: LevelSchema.nullable(),
});
export type CompilationTimelineEvent = z.infer<typeof CompilationTimelineEventSchema>;
export const CompilationTimelineEventArraySchema = z.array(CompilationTimelineEventSchema);

export type CompilationTagInfo = {
    tagName: string;
    attributes: Record<string, string>;
    children: CompilationTagInfo[];
};

export const CompilationTagInfoSchema: z.ZodType<CompilationTagInfo> = z.object({
    tagName: text,
    attributes: z.record(text, text),
    children: z.array(z.lazy(() => CompilationTagInfoSchema)).nullish().transform(children => children ?? []),
});

export const CompilationQueuedInfoSchema = z.object({
    attributes: z.record(text, text).optional(),
    stampMillis: num.nullable(),
    level: LevelSchema.nullable(),
    additionalTags: z.array(CompilationTagInfoSchema).nullish().transform(tags => tags ?? []),
});

export const UncommonTrapInfoSchema = z.object({
    bci: num.nullable(),
    attributes: z.record(text, text),
});

export type UncommonTrapInfo = z.infer<typeof UncommonTrapInfoSchema>;

export const CompilationTaskInfoSchema = z.object({
    attributes: z.record(text, text).optional(),
    stampMillis: num.nullable(),
    compiler: CompilerSchema.nullable(),
    level: LevelSchema.nullable(),
    compilationKind: CompilationKindSchema.nullable(),
    uncommonTraps: z.array(UncommonTrapInfoSchema).nullish().transform(traps => traps ?? []),
    additionalTags: z.array(CompilationTagInfoSchema).nullish().transform(tags => tags ?? []),
});

export const CompilationTaskDoneInfoSchema = z.object({
    attributes: z.record(text, text).optional(),
    stampMillis: num.nullable().optional(),
    additionalTags: z.array(CompilationTagInfoSchema).nullish().transform(tags => tags ?? []),
});

export const CompilationNmethodInfoSchema = z.object({
    attributes: z.record(text, text).optional(),
    stampMillis: num.nullable(),
    compiler: CompilerSchema.nullable(),
    level: LevelSchema.nullable(),
    compilationKind: CompilationKindSchema.nullable(),
    additionalTags: z.array(CompilationTagInfoSchema).nullish().transform(tags => tags ?? []),
});

export const CompilationTimelineEntrySchema = z.object({
    compileId: text.nullable(),
    failureReason: text.nullable(),
    taskFailed: flag,
    queued: CompilationQueuedInfoSchema.nullable(),
    task: CompilationTaskInfoSchema.nullable(),
    taskDone: CompilationTaskDoneInfoSchema.nullable(),
    nmethod: CompilationNmethodInfoSchema.nullable(),
}).transform(entry => ({
    ...entry,
    installed: entry.nmethod !== null,
}));

export type CompilationTimelineEntry = z.infer<typeof CompilationTimelineEntrySchema>;

export const CompiledMethodInfoSchema = z.object({
    methodId: text,
    methodName: text,
    signature: text.nullable(),
    returnTypeName: text.nullable(),
    paramTypeNames: strings.nullable(),
    modifiers: text.nullable(),
    constructor: flag,
    bytecodeSizeBytes: num.nullable(),
    bytecodeInstructionCount: num.nullable(),
    exceptionHandlerCount: num.nullable(),
    lineTableEntryCount: num.nullable(),
    firstSourceLine: num.nullable(),
    lastSourceLine: num.nullable(),
    compilationTimelineEntries: CompilationTimelineEntrySchema.array(),
});
export type CompiledMethodInfo = z.infer<typeof CompiledMethodInfoSchema>;

export const MethodPackageCountsSchema = z.record(text, num);
export type MethodPackageCounts = z.infer<typeof MethodPackageCountsSchema>;

export type PackageOption = { name: string; count: number };

export const HistogramPointSchema = z.object({
    value: num,
    count: num,
});
export type HistogramPoint = z.infer<typeof HistogramPointSchema>;
export const HistogramPointArraySchema = z.array(HistogramPointSchema);

export const ErrorBodySchema = z.object({
    code: ErrorCodeSchema,
    message: text,
});

export const CodeCacheEventTypeSchema = z.enum(["COMPILATION", "SWEEPER", "CACHE_FULL"]);
export type CodeCacheEventType = z.infer<typeof CodeCacheEventTypeSchema>;

export const CodeCacheEventInfoSchema = z.object({
    type: CodeCacheEventTypeSchema,
    timestampMillis: num,
    freeCodeCacheBytes: num
});
export type CodeCacheEventInfo = z.infer<typeof CodeCacheEventInfoSchema>;

export const CodeCacheEventInfoArraySchema = z.array(CodeCacheEventInfoSchema);