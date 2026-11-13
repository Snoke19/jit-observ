import type {CompilationEntry, CompiledMethod, CompiledMethodsReport} from '@/lib/api';

/**
 * Derived, per-method view model for the methods table. Everything here is
 * computed from the compilation records the backend already returns — no
 * data is duplicated or re-fetched. "Latest" always means by log timestamp
 * (JVM uptime seconds) with record order as the tiebreaker.
 */

/** Compiler actually responsible for an attempt; c2n records the kind, not the compiler field. */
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

/** HotSpot tiered-compilation level names for display next to the number. */
export const LEVEL_LABELS: Record<number, string> = {
    0: 'no tier',
    1: 'C1 simple',
    2: 'C1 limited profile',
    3: 'C1 full profile',
    4: 'C2',
};

/**
 * Factual lifecycle state of a method, derived from what the log can
 * establish. "Emitted" does NOT claim the code is currently active — the
 * log may simply end before an invalidation. Statuses describe either the
 * latest emission or, when nothing was emitted, the attempts.
 */
export type MethodStatus =
    | 'emitted'
    | 'invalidated'
    | 'deoptimized'
    | 'failed'
    | 'unfinished'
    | 'not-emitted';

export const METHOD_STATUS_LABELS: Record<MethodStatus, string> = {
    emitted: 'Emitted',
    invalidated: 'Invalidated',
    deoptimized: 'Deoptimized',
    failed: 'Failed',
    unfinished: 'Unfinished',
    'not-emitted': 'Not emitted',
};

export type MethodSummary = {
    method: CompiledMethod;
    /** Latest compilation attempt (any outcome). */
    latestAttempt: CompilationEntry;
    /** Latest successful emission (nmethod install); null when none emitted. */
    latestEmission: CompilationEntry | null;
    /** Compiler of the latest emission, falling back to the latest attempt. */
    compiler: CompilerKey;
    /** Tier of the latest emission, falling back to the latest attempt. */
    level: number | null;
    attempts: number;
    emissions: number;
    /** Native size of the latest emission; null = unknown (no nmsize) or never emitted. */
    nativeSize: number | null;
    /** Latest successful emission time (uptime seconds); null when nothing emitted. */
    lastEmitSeconds: number | null;
    status: MethodStatus;
    /** Any attempt was an on-stack replacement. */
    hasOsr: boolean;
};

/** First defined timestamp of an attempt; null when the log carries none. */
function attemptTime(entry: CompilationEntry): number | null {
    return entry.queuedSeconds ?? entry.startSeconds ?? entry.emitSeconds ?? null;
}

function latestBy(compilations: CompilationEntry[], timeOf: (entry: CompilationEntry) => number | null): CompilationEntry {
    let latest = compilations[0];
    let latestTime = timeOf(latest);

    for (let index = 1; index < compilations.length; index += 1) {
        const entry = compilations[index];
        const time = timeOf(entry);
        if (latestTime === null || (time !== null && time >= latestTime)) {
            latest = entry;
            latestTime = time;
        }
    }

    return latest;
}

function statusOf(method: CompiledMethod, latestEmission: CompilationEntry | null): MethodStatus {
    if (latestEmission === null) {
        if (method.compilations.some((entry) => entry.failed)) {
            return 'failed';
        }

        if (method.compilations.some((entry) => entry.unfinished)) {
            return 'unfinished';
        }

        return 'not-emitted';
    }

    const lifecycle = latestEmission.lifecycle;
    if (lifecycle.invalidationCount > 0) {
        return 'invalidated';
    }

    if (lifecycle.deoptReasons.length > 0) {
        return 'deoptimized';
    }

    return 'emitted';
}

export function summarizeMethod(method: CompiledMethod): MethodSummary | null {
    if (method.compilations.length === 0) {
        return null;
    }

    const emitted = method.compilations.filter((entry) => entry.emitted);
    const latestEmission = emitted.length > 0 ? latestBy(emitted, (entry) => entry.emitSeconds) : null;
    const latestAttempt = latestBy(method.compilations, attemptTime);
    const basis = latestEmission ?? latestAttempt;

    return {
        method,
        latestAttempt,
        latestEmission,
        compiler: compilerOf(basis),
        level: basis.level,
        attempts: method.compilationCount,
        emissions: method.emittedCount,
        nativeSize: latestEmission?.nativeSize ?? null,
        lastEmitSeconds: method.lastEmitSeconds,
        status: statusOf(method, latestEmission),
        hasOsr: method.compilations.some((entry) => entry.osr),
    };
}

/** Summaries for every listed method, in the backend's (class, member) order. */
export function deriveMethodSummaries(report: CompiledMethodsReport): MethodSummary[] {
    return report.methods
        .map(summarizeMethod)
        .filter((summary): summary is MethodSummary => summary !== null);
}

/**
 * Stable identity of a listed method. memberSignature alone is not unique —
 * overloads share the fully qualified name and differ only in parameters.
 */
export function methodKey(method: CompiledMethod): string {
    return `${method.memberSignature}(${method.paramTypeNames?.join(',') ?? ''})`;
}

/** Distinct tiers present in the summaries, ascending; null tiers excluded. */
export function availableLevels(summaries: MethodSummary[]): number[] {
    const levels = new Set<number>();
    for (const summary of summaries) {
        if (summary.level !== null) {
            levels.add(summary.level);
        }
    }

    return [...levels].sort((a, b) => a - b);
}
