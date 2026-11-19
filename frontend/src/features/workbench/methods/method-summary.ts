import type {CompilationKind, CompiledMethod, CompiledMethodsReport, Compiler, Level} from '@/lib/api/types.ts';

export type CompilerKey = 'C1' | 'C2' | 'UNKNOWN' | 'c1' | 'c2' | 'unknown';

/** One method reduced to its last compilation. */
export type MethodSummary = {
    method: CompiledMethod;
    lastCompiler: Compiler;
    lastLevel: Level | null;
    compilations: number;
    c1Count: number;
    c2Count: number;
    executions: number | null;
    hasOsr: boolean;
};

export const COMPILER_LABELS: Record<string, string> = {
    C1: 'C1',
    C2: 'C2',
    UNKNOWN: 'Unknown',
    c1: 'C1',
    c2: 'C2',
    unknown: 'Unknown',
};

export const TIER_CLASS: Record<string, string> = {
    C1: 'border-info/20 bg-info/10 text-info',
    C2: 'border-success/20 bg-success/10 text-success',
    UNKNOWN: 'border-border bg-muted text-muted-foreground',
    c1: 'border-info/20 bg-info/10 text-info',
    c2: 'border-success/20 bg-success/10 text-success',
    unknown: 'border-border bg-muted text-muted-foreground',
};

export const COMPILER_COLORS: Record<Compiler, string> = {
    C1: 'bg-info',
    C2: 'bg-success',
    UNKNOWN: 'bg-chart-4',
};

export const COMPILATION_KIND_LABELS: Record<CompilationKind, string> = {
    NORMAL: 'Normal',
    OSR: 'OSR',
    C2N: 'Native wrapper',
    C2I: 'Interpreter adapter',
    AOT: 'AOT',
    AOT_PRELOAD: 'AOT preload',
    CONTINUATION_NATIVE: 'Continuation native',
    UNKNOWN: 'Unknown',
};

export const COMPILATION_KIND_CLASS: Record<CompilationKind, string> = {
    NORMAL: 'border-info/30 bg-info/10 text-info',
    OSR: 'border-warning/30 bg-warning/10 text-warning',
    C2N: 'border-success/30 bg-success/10 text-success',
    C2I: 'border-chart-2/30 bg-chart-2/10 text-chart-2',
    AOT: 'border-chart-3/30 bg-chart-3/10 text-chart-3',
    AOT_PRELOAD: 'border-chart-1/30 bg-chart-1/10 text-chart-1',
    CONTINUATION_NATIVE: 'border-chart-4/30 bg-chart-4/10 text-chart-4',
    UNKNOWN: 'border-border bg-muted/50 text-muted-foreground',
};

export function formatLevel(level: Level | string | null): string {
    if (!level) return '—';
    return level.replace('LEVEL_', 'L');
}

export function summarizeMethod(method: CompiledMethod): MethodSummary {
    return {
        method,
        lastCompiler: method.lastCompiler,
        lastLevel: method.lastLevel,
        compilations: method.totalCompiles,
        c1Count: method.compilerCounts['C1'] ?? 0,
        c2Count: method.compilerCounts['C2'] ?? 0,
        executions: method.iicount,
        hasOsr: method.lastCompilationKind === 'OSR'
    };
}

export function deriveMethodSummaries(report: CompiledMethodsReport): MethodSummary[] {
    return report.methods.map(summarizeMethod);
}

export function methodKey(method: CompiledMethod, index?: number): string {
    const prefix = method.signature ? `${method.signature}.${method.methodName}` : method.methodName;
    return method.compileId ? `${prefix}#${method.compileId}` : (index !== undefined ? `${prefix}:${index}` : prefix);
}
