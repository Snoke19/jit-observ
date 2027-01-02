import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {COMPILATION_KIND_LABELS} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';
import {COMPILER_LABELS} from '@/lib/api/types/compiler.ts';

export type ClassificationEvent = {
    className: string;
    label: string;
    token: string;
    outline?: boolean;
};

type Family = 'c1' | 'c2' | 'stub' | 'aot' | null;
type Treatment = 'tint' | 'deep' | 'outline' | 'muted' | 'plain';

export type ClassificationResolution = {
    family: Family;
    treatment: Treatment;
    label: string;
    title: string;
};

const KIND_TITLES: Record<CompilationKind, string> = {
    UNLOADED: 'Unloaded — emitted code no longer loaded in the code cache',
    OSR: 'On-stack replacement compilation',
    C2N: 'Native wrapper — lets Java code invoke a native method through the compiled calling convention',
    C2I: 'Interpreter adapter — transfers execution from compiled code to the interpreter',
    AOT: 'AOT — ahead-of-time compilation',
    AOT_PRELOAD: 'AOT preload — code preloaded ahead of normal execution',
    CONTINUATION_NATIVE: 'Continuation native — native code for JVM continuation support',
    UNKNOWN: 'Unknown — compilation kind not recognized by the parser',
};

export function resolveClassification(compiler: Compiler | null, kind: CompilationKind | null): ClassificationResolution {
    switch (kind) {
        case 'UNLOADED':
            return {
                family: null,
                treatment: 'muted',
                label: COMPILATION_KIND_LABELS.UNLOADED,
                title: KIND_TITLES.UNLOADED,
            };
        case 'UNKNOWN':
            return {
                family: null,
                treatment: 'outline',
                label: COMPILATION_KIND_LABELS.UNKNOWN,
                title: KIND_TITLES.UNKNOWN,
            };
        case 'OSR':
            if (compiler === 'C1' || compiler === 'C2') {
                return {
                    family: compiler === 'C1' ? 'c1' : 'c2',
                    treatment: 'deep',
                    label: `${COMPILER_LABELS[compiler]} ${COMPILATION_KIND_LABELS.OSR}`,
                    title: `${KIND_TITLES.OSR} (${COMPILER_LABELS[compiler]})`,
                };
            }
            break;
        case 'C2N':
            return {
                family: 'stub',
                treatment: 'tint',
                label: COMPILATION_KIND_LABELS.C2N,
                title: KIND_TITLES.C2N,
            };
        case 'C2I':
            return {
                family: 'stub',
                treatment: 'deep',
                label: COMPILATION_KIND_LABELS.C2I,
                title: KIND_TITLES.C2I,
            };
        case 'CONTINUATION_NATIVE':
            return {
                family: 'stub',
                treatment: 'outline',
                label: COMPILATION_KIND_LABELS.CONTINUATION_NATIVE,
                title: KIND_TITLES.CONTINUATION_NATIVE,
            };
        case 'AOT':
            return {
                family: 'aot',
                treatment: 'tint',
                label: COMPILATION_KIND_LABELS.AOT,
                title: KIND_TITLES.AOT,
            };
        case 'AOT_PRELOAD':
            return {
                family: 'aot',
                treatment: 'deep',
                label: COMPILATION_KIND_LABELS.AOT_PRELOAD,
                title: KIND_TITLES.AOT_PRELOAD,
            };
        case null:
            if (compiler === 'C1' || compiler === 'C2') {
                return {
                    family: compiler === 'C1' ? 'c1' : 'c2',
                    treatment: 'tint',
                    label: COMPILER_LABELS[compiler],
                    title: `Compiled by the ${COMPILER_LABELS[compiler]} compiler`,
                };
            }
            break;
    }
    return {
        family: null,
        treatment: 'plain',
        label: 'N/A',
        title: 'No compiler classification — queued only, failed, or unrecognized compiler',
    };
}

const EVENT_FILL_CLASSES: Record<Exclude<Family, null>, string> = {
    c1: 'bg-compiler-c1',
    c2: 'bg-compiler-c2',
    stub: 'bg-compiler-stub',
    aot: 'bg-compiler-aot',
};

const EVENT_DEEP_CLASSES: Record<Exclude<Family, null>, string> = {
    c1: 'bg-compiler-c1-deep',
    c2: 'bg-compiler-c2-deep',
    stub: 'bg-compiler-stub-deep',
    aot: 'bg-compiler-aot-deep',
};

const EVENT_OUTLINE_CLASSES: Record<Exclude<Family, null>, string> = {
    c1: 'border border-compiler-c1',
    c2: 'border border-compiler-c2',
    stub: 'border border-compiler-stub',
    aot: 'border border-compiler-aot',
};

const EVENT_FILL_TOKENS: Record<Exclude<Family, null>, string> = {
    c1: '--compiler-c1',
    c2: '--compiler-c2',
    stub: '--compiler-stub',
    aot: '--compiler-aot',
};

const EVENT_DEEP_TOKENS: Record<Exclude<Family, null>, string> = {
    c1: '--compiler-c1-deep',
    c2: '--compiler-c2-deep',
    stub: '--compiler-stub-deep',
    aot: '--compiler-aot-deep',
};

export function classificationEvent(compiler: Compiler | null, kind: CompilationKind | null): ClassificationEvent {
    const {family, treatment, label} = resolveClassification(compiler, kind);

    switch (treatment) {
        case 'tint':
            return {
                className: EVENT_FILL_CLASSES[family!],
                label,
                token: EVENT_FILL_TOKENS[family!],
            };
        case 'deep':
            return {
                className: EVENT_DEEP_CLASSES[family!],
                label,
                token: EVENT_DEEP_TOKENS[family!],
            };
        case 'outline':
            return {
                className: family ? EVENT_OUTLINE_CLASSES[family] : 'border border-muted-foreground',
                label,
                token: family ? EVENT_FILL_TOKENS[family] : '--muted-foreground',
                outline: true,
            };
        case 'muted':
            return {
                className: 'bg-compiler-unloaded',
                label,
                token: '--compiler-unloaded',
            };
        case 'plain':
            return {
                className: 'bg-muted-foreground',
                label,
                token: '--muted-foreground',
            };
    }
}
