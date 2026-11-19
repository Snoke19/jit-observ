import type {CompiledMethod, CompiledMethodsReport, Compiler, Level} from '@/lib/api/types.ts';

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
