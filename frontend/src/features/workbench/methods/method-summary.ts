import type {CompiledMethod, CompiledMethodsReport, Compiler, Level} from '@/lib/api/types.ts';

export type CompilerKey = 'C1' | 'C2' | 'C2N' | 'UNKNOWN' | 'c1' | 'c2' | 'c2n' | 'unknown';

export const COMPILER_LABELS: Record<string, string> = {
    C1: 'C1',
    C2: 'C2',
    C2N: 'C2N',
    UNKNOWN: 'Unknown',
    c1: 'C1',
    c2: 'C2',
    c2n: 'C2N',
    unknown: 'Unknown',
};

export const TIER_CLASS: Record<string, string> = {
    C1: 'border-info/20 bg-info/10 text-info',
    C2: 'border-success/20 bg-success/10 text-success',
    C2N: 'border-border bg-muted text-muted-foreground',
    UNKNOWN: 'border-border bg-muted text-muted-foreground',
    c1: 'border-info/20 bg-info/10 text-info',
    c2: 'border-success/20 bg-success/10 text-success',
    c2n: 'border-border bg-muted text-muted-foreground',
    unknown: 'border-border bg-muted text-muted-foreground',
};

export function formatLevel(level: Level | string | null): string {
    if (!level) return '—';
    return level.replace('LEVEL_', 'L');
}

export type MethodSummary = {
    method: CompiledMethod;
    lastCompiler: Compiler;
    lastLevel: Level | null;
    compilations: number;
    c1Count: number;
    c2Count: number;
    c2nCount: number;
    executions: number | null;
    hasOsr: boolean;
};

export function summarizeMethod(method: CompiledMethod): MethodSummary {
    return {
        method,
        lastCompiler: method.lastCompiler,
        lastLevel: method.lastLevel,
        compilations: method.totalCompiles,
        c1Count: method.compilerCounts['C1'] ?? 0,
        c2Count: method.compilerCounts['C2'] ?? 0,
        c2nCount: method.compilerCounts['C2N'] ?? 0,
        executions: method.iicount,
        hasOsr: method.lastCompilationKind === 'OSR',
    };
}

export function deriveMethodSummaries(report: CompiledMethodsReport): MethodSummary[] {
    return report.methods.map(summarizeMethod);
}

export function methodKey(method: CompiledMethod, index?: number): string {
    const prefix = method.signature ? `${method.signature}.${method.methodName}` : method.methodName;
    return method.lastCompileId
        ? `${prefix}#${method.lastCompileId}`
        : (index !== undefined ? `${prefix}:${index}` : prefix);
}
