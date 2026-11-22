export const CompilationKind = {
    UNLOADED: 'UNLOADED',
    OSR: 'OSR',
    C2N: 'C2N',
    C2I: 'C2I',
    AOT: 'AOT',
    AOT_PRELOAD: 'AOT_PRELOAD',
    CONTINUATION_NATIVE: 'CONTINUATION_NATIVE',
    UNKNOWN: 'UNKNOWN',
} as const;

export type CompilationKind = (typeof CompilationKind)[keyof typeof CompilationKind];

export const COMPILATION_KIND_LABELS: Record<CompilationKind, string> = {
    [CompilationKind.UNLOADED]: 'Unloaded',
    [CompilationKind.OSR]: 'OSR',
    [CompilationKind.C2N]: 'C2N',
    [CompilationKind.C2I]: 'C2I',
    [CompilationKind.AOT]: 'AOT',
    [CompilationKind.AOT_PRELOAD]: 'AOT Preload',
    [CompilationKind.CONTINUATION_NATIVE]: 'Continuation Native',
    [CompilationKind.UNKNOWN]: 'Unknown',
};
