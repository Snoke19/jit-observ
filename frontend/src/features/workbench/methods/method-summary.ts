import type {CompilationEntry, CompiledMethod, CompiledMethodsReport} from '@/lib/api/types.ts';

export type CompilerKey = 'c1' | 'c2' | 'c2n' | 'unknown';

export const COMPILER_LABELS: Record<CompilerKey, string> = {
    c1: 'C1',
    c2: 'C2',
    c2n: 'C2N',
    unknown: 'Unknown',
};

export function compilerOf(entry: CompilationEntry): CompilerKey {
    if (entry.c2n) {
        return 'c2n';
    }

    if (entry.compiler === 'c1' || entry.compiler === 'c2') {
        return entry.compiler;
    }

    return 'unknown';
}

export type MethodSummary = {
    method: CompiledMethod;
    /**
     * Compiler of the latest real compilation (any outcome) — the "last
     * compilation state". C2N records are runtime stubs, not compilations, so
     * they only count when the method has nothing else.
     */
    lastCompiler: CompilerKey;
    /** Unique compilation tasks recorded for the method. */
    compilations: number;
    /** Tasks compiled by C1 / C2 (c2n stubs and unknown compounders are neither). */
    c1Count: number;
    c2Count: number;
    /** Recorded deoptimization events across all compilations (lifecycle deoptReasons). */
    deoptCount: number;
    /** Invocation count (iicount) of the latest attempt that recorded one; null = unavailable. */
    executions: number | null;
    /** Any attempt was an on-stack replacement. */
    hasOsr: boolean;
};

function attemptTime(entry: CompilationEntry): number | null {
    return entry.queuedSeconds ?? entry.startSeconds ?? entry.emitSeconds ?? null;
}

function latestAttemptOf(compilations: CompilationEntry[]): CompilationEntry {
    let latest = compilations[0];
    let latestTime = attemptTime(latest);

    for (let index = 1; index < compilations.length; index += 1) {
        const entry = compilations[index];
        const time = attemptTime(entry);
        if (latestTime === null || (time !== null && time >= latestTime)) {
            latest = entry;
            latestTime = time;
        }
    }

    return latest;
}

function lastCompilationOf(compilations: CompilationEntry[]): CompilationEntry {
    const compiled = compilations.filter((entry) => !entry.c2n);
    return latestAttemptOf(compiled.length > 0 ? compiled : compilations);
}

function latestInvocationCount(compilations: CompilationEntry[]): number | null {
    let latestCount: number | null = null;
    let latestTime: number | null = null;

    for (const entry of compilations) {
        if (entry.iicount === null) {
            continue;
        }

        const time = attemptTime(entry);
        if (latestCount === null || latestTime === null || (time !== null && time >= latestTime)) {
            latestCount = entry.iicount;
            latestTime = time;
        }
    }

    return latestCount;
}

export function summarizeMethod(method: CompiledMethod): MethodSummary | null {
    if (method.compilations.length === 0) {
        return null;
    }

    return {
        method,
        lastCompiler: compilerOf(lastCompilationOf(method.compilations)),
        compilations: method.compilations.length,
        c1Count: method.compilations.filter((entry) => compilerOf(entry) === 'c1').length,
        c2Count: method.compilations.filter((entry) => compilerOf(entry) === 'c2').length,
        deoptCount: method.compilations.reduce(
            (sum, entry) => sum + entry.lifecycle.deoptReasons.length,
            0,
        ),
        executions: latestInvocationCount(method.compilations),
        hasOsr: method.compilations.some((entry) => entry.osr),
    };
}

export function deriveMethodSummaries(report: CompiledMethodsReport): MethodSummary[] {
    return report.methods
        .map(summarizeMethod)
        .filter((summary): summary is MethodSummary => summary !== null);
}


export function methodKey(method: CompiledMethod): string {
    return `${method.memberSignature}(${method.paramTypeNames?.join(',') ?? ''})`;
}
