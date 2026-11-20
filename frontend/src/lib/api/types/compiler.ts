export const Compiler = {
    C1: 'C1',
    C2: 'C2',
    STALE_TASK: 'STALE_TASK',
} as const;

export type Compiler = typeof Compiler[keyof typeof Compiler];

export type CompilerMeta = {
    label: string;
    color: string;
    tierClass: string;
};

export const COMPILER_META: Record<Compiler, CompilerMeta> = {
    [Compiler.C1]: {
        label: 'C1',
        color: 'bg-info',
        tierClass: 'border-info/20 bg-info/10 text-info',
    },
    [Compiler.C2]: {
        label: 'C2',
        color: 'bg-success',
        tierClass: 'border-success/20 bg-success/10 text-success',
    },
    [Compiler.STALE_TASK]: {
        label: 'S/T',
        color: 'bg-chart-4',
        tierClass: 'border-border bg-muted text-muted-foreground',
    },
};

export const COMPILER_LABELS: Record<Compiler, string> = Object.fromEntries(
    Object.entries(COMPILER_META).map(([key, meta]) => [key, meta.label]),
) as Record<Compiler, string>;

export const COMPILER_COLORS: Record<Compiler, string> = Object.fromEntries(
    Object.entries(COMPILER_META).map(([key, meta]) => [key, meta.color]),
) as Record<Compiler, string>;

export const TIER_CLASS: Record<Compiler, string> = Object.fromEntries(
    Object.entries(COMPILER_META).map(([key, meta]) => [key, meta.tierClass]),
) as Record<Compiler, string>;