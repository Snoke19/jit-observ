import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {COMPILATION_KIND_LABELS} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';
import {COMPILER_LABELS} from '@/lib/api/types/compiler.ts';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {getCompiler} from '@/lib/compilation-metadata.ts';
import {type ClassificationResolution, resolveClassification} from '@/lib/colors/compiler-colors.ts';

export type ClassificationBadge = {
    className: string;
    label: string;
    title: string;
};

type Family = 'c1' | 'c2' | 'stub' | 'aot';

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

const TINT_CLASSES: Record<Family, string> = {
    c1: 'bg-compiler-c1/10 text-compiler-c1',
    c2: 'bg-compiler-c2/10 text-compiler-c2',
    stub: 'bg-compiler-stub/10 text-compiler-stub',
    aot: 'bg-compiler-aot/10 text-compiler-aot',
};

const DEEP_CLASSES: Record<Family, string> = {
    c1: 'bg-compiler-c1-deep/10 text-compiler-c1-deep',
    c2: 'bg-compiler-c2-deep/10 text-compiler-c2-deep',
    stub: 'bg-compiler-stub-deep/10 text-compiler-stub-deep',
    aot: 'bg-compiler-aot-deep/10 text-compiler-aot-deep',
};

const OUTLINE_CLASSES: Record<Family, string> = {
    c1: 'border border-compiler-c1 text-compiler-c1',
    c2: 'border border-compiler-c2 text-compiler-c2',
    stub: 'border border-compiler-stub text-compiler-stub',
    aot: 'border border-compiler-aot text-compiler-aot',
};

const NEUTRAL_OUTLINE_CLASS = 'border border-muted-foreground text-muted-foreground';
const MUTED_CLASS = 'bg-compiler-unloaded/12 text-compiler-unloaded';
const PLAIN_CLASS = 'bg-muted/50 text-muted-foreground';

function badgeClass(resolution: ClassificationResolution): string {
    const {family, treatment} = resolution;

    switch (treatment) {
        case 'tint':
            return TINT_CLASSES[family!];
        case 'deep':
            return DEEP_CLASSES[family!];
        case 'outline':
            return family ? OUTLINE_CLASSES[family] : NEUTRAL_OUTLINE_CLASS;
        case 'muted':
            return MUTED_CLASS;
        case 'plain':
            return PLAIN_CLASS;
    }
}

function toBadge(resolution: ClassificationResolution): ClassificationBadge {
    return {
        className: badgeClass(resolution),
        label: resolution.label,
        title: resolution.title,
    };
}

export function visibleCompilerBadge(entry: CompilationTimelineEntry): ClassificationBadge | null {
    const compiler = getCompiler(entry);
    return compiler ? classificationBadge(compiler, null) : null;
}

export function classificationBadge(compiler: Compiler | null, kind: CompilationKind | null): ClassificationBadge {
    return toBadge(resolveClassification(compiler, kind));
}

export function kindBadge(kind: CompilationKind, compiler?: Compiler | null,): ClassificationBadge {
    if (kind === 'OSR') {
        return {
            className: compiler === 'C1' || compiler === 'C2'
                ? DEEP_CLASSES[compiler === 'C1' ? 'c1' : 'c2']
                : NEUTRAL_OUTLINE_CLASS,
            label: COMPILATION_KIND_LABELS.OSR,
            title: compiler === 'C1' || compiler === 'C2'
                ? `${KIND_TITLES.OSR} (${COMPILER_LABELS[compiler]})`
                : KIND_TITLES.OSR,
        };
    }

    return toBadge(resolveClassification(null, kind));
}
