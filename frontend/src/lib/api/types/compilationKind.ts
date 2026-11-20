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

export type CompilationKindMeta = {
    label: string;
    pill: string;
};

export const COMPILATION_KIND_META: Record<CompilationKind, CompilationKindMeta> = {
    [CompilationKind.UNLOADED]: {
        label: 'Unloaded',
        pill: 'border-warning/30 bg-warning/10 text-warning',
    },
    [CompilationKind.OSR]: {
        label: 'OSR',
        pill: 'border-warning/30 bg-warning/10 text-warning',
    },
    [CompilationKind.C2N]: {
        label: 'C2N',
        pill: 'border-success/30 bg-success/10 text-success',
    },
    [CompilationKind.C2I]: {
        label: 'C2I',
        pill: 'border-chart-2/30 bg-chart-2/10 text-chart-2',
    },
    [CompilationKind.AOT]: {
        label: 'AOT',
        pill: 'border-chart-3/30 bg-chart-3/10 text-chart-3',
    },
    [CompilationKind.AOT_PRELOAD]: {
        label: 'AOT Preload',
        pill: 'border-chart-1/30 bg-chart-1/10 text-chart-1',
    },
    [CompilationKind.CONTINUATION_NATIVE]: {
        label: 'Continuation Native',
        pill: 'border-chart-4/30 bg-chart-4/10 text-chart-4',
    },
    [CompilationKind.UNKNOWN]: {
        label: 'Unknown',
        pill: 'border-border bg-muted/50 text-muted-foreground',
    },
};

export const COMPILATION_KIND_LABELS = Object.fromEntries(
    Object.entries(COMPILATION_KIND_META).map(([k, v]) => [k, v.label]),
) as Record<CompilationKind, string>;

export const COMPILATION_KIND_CLASS = Object.fromEntries(
    Object.entries(COMPILATION_KIND_META).map(([k, v]) => [k, v.pill]),
) as Record<CompilationKind, string>;
