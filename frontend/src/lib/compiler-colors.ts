import type {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {COMPILATION_KIND_LABELS} from '@/lib/api/types/compilationKind.ts';
import type {Compiler} from '@/lib/api/types/compiler.ts';
import {COMPILER_LABELS} from '@/lib/api/types/compiler.ts';
import type {CompilationTimelineEntry} from "./api/types";
import {compilerOf} from "./compilation.ts";

/**
 * Central color mapping for compiler / compilation-kind classification.
 *
 * The rule set (validated against the backend in `Compiler.classify` /
 * `CompilationKind.from`, and against a real parsed log):
 *
 * - Compiler identity is a hue family: C1 = azure (215°), C2 = magenta
 *   (335°). The tonal step (base vs deep) inside the family expresses the
 *   compilation kind, so OSR reads as the same *kind of variation* under
 *   both compilers.
 * - C2N, C2I and CONTINUATION_NATIVE are runtime-generated native glue
 *   whose nmethod records carry no compiler attribute in real logs, so
 *   they own the violet "runtime stub" family instead of borrowing C2's
 *   hue: C2N base tint, C2I deep tint, CONTINUATION_NATIVE hollow outline.
 * - AOT and AOT_PRELOAD own the green family (base / deep) for the same
 *   reason.
 * - UNLOADED is a shared muted cool-gray regardless of compiler; UNKNOWN
 *   is the shared neutral outline; a compilation with neither a compiler
 *   nor a kind (queued-only, failed, unrecognized compiler) is quiet gray.
 * - STALE_TASK is a lifecycle state, not a compiler: a stale task never
 *   emitted, so it can never carry a kind. It gets the shared warm-gray
 *   state treatment, deliberately far from destructive/warning semantics.
 *
 * Classification colors never encode importance: the deep step is darker
 * (not brighter/more saturated), and no family reuses the success,
 * warning, destructive, info or chart hues. Hue is never the only cue —
 * every badge carries its text label.
 *
 * All colors come from the `--compiler-*` tokens in `src/index.css`. Text
 * and boundary contrast is enforced reproducibly by
 * `src/test/lib/compiler-color-contrast.test.ts`, which reads the tokens
 * from that file and checks WCAG 2.2 AA (>= 4.5:1 for text on every
 * surface these pills can sit on — card, zebra muted/35, hover accent/60
 * and muted/50 bands — in both themes, with text measured on its own tint
 * pill) and >= 3:1 for solid event fills and outline boundaries (WCAG
 * 1.4.11 non-text). The token-level model was additionally confirmed
 * against computed values rendered by Chromium.
 */

/** Pill styling for one classification value, ready for a `className`. */
export type ClassificationBadge = {
    className: string;
    label: string;
    /** Full description for `title`/tooltip; never truncated. */
    title: string;
};

/** Timeline / distribution segment styling for one classification value. */
export type ClassificationEvent = {
    className: string;
    label: string;
};

type Family = 'c1' | 'c2' | 'stub' | 'aot' | null;
type Treatment = 'tint' | 'deep' | 'outline' | 'muted' | 'stale' | 'plain';

type Resolution = {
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

/**
 * The single place that knows which (compiler, kind) pair maps to which
 * family and treatment. Kind-owned families (stub/AOT) ignore the compiler
 * field because real logs attribute those kinds to no compiler; UNLOADED
 * and UNKNOWN ignore it because they are shared treatments.
 */
function resolve(compiler: Compiler | null, kind: CompilationKind | null): Resolution {
    if (compiler === 'STALE_TASK') {
        // Domain invariant, guaranteed structurally by the extraction path:
        // Compiler.classify assigns STALE_TASK only when nothing was emitted,
        // and the kind is read from the <nmethod> record only (JITWatch's
        // Compilation.getCompiledAttributes) — so STALE_TASK always arrives
        // with a null kind, whatever the queued tags carried. Proven by
        // CompiledMethodsExtractorTest#test_stale_task_never_carries_a_compilation_kind.
        // The mapping still ignores any kind here on purpose: the defensive
        // pin in compiler-colors.test.ts keeps that fallback explicit.
        return {
            family: null,
            treatment: 'stale',
            label: COMPILER_LABELS.STALE_TASK,
            title: 'Stale task — queued compilation made obsolete before it emitted',
        };
    }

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
        case 'OSR': {
            // OSR is a tonal variant of the compiling compiler's family.
            // Without a compiler there is no family to vary, so it falls to
            // the unclassified treatment.
            if (compiler === 'C1' || compiler === 'C2') {
                return {
                    family: compiler === 'C1' ? 'c1' : 'c2',
                    treatment: 'deep',
                    label: `${COMPILER_LABELS[compiler]} ${COMPILATION_KIND_LABELS.OSR}`,
                    title: `${KIND_TITLES.OSR} (${COMPILER_LABELS[compiler]})`,
                };
            }
            break;
        }
        case 'C2N':
            return {family: 'stub', treatment: 'tint', label: COMPILATION_KIND_LABELS.C2N, title: KIND_TITLES.C2N};
        case 'C2I':
            return {family: 'stub', treatment: 'deep', label: COMPILATION_KIND_LABELS.C2I, title: KIND_TITLES.C2I};
        case 'CONTINUATION_NATIVE':
            return {
                family: 'stub',
                treatment: 'outline',
                label: COMPILATION_KIND_LABELS.CONTINUATION_NATIVE,
                title: KIND_TITLES.CONTINUATION_NATIVE,
            };
        case 'AOT':
            return {family: 'aot', treatment: 'tint', label: COMPILATION_KIND_LABELS.AOT, title: KIND_TITLES.AOT};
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

const TINT_CLASSES: Record<Exclude<Family, null>, string> = {
    c1: 'bg-compiler-c1/10 text-compiler-c1',
    c2: 'bg-compiler-c2/10 text-compiler-c2',
    stub: 'bg-compiler-stub/10 text-compiler-stub',
    aot: 'bg-compiler-aot/10 text-compiler-aot',
};

const DEEP_CLASSES: Record<Exclude<Family, null>, string> = {
    c1: 'bg-compiler-c1-deep/10 text-compiler-c1-deep',
    c2: 'bg-compiler-c2-deep/10 text-compiler-c2-deep',
    stub: 'bg-compiler-stub-deep/10 text-compiler-stub-deep',
    aot: 'bg-compiler-aot-deep/10 text-compiler-aot-deep',
};

const OUTLINE_CLASSES: Record<Exclude<Family, null>, string> = {
    c1: 'border border-compiler-c1 text-compiler-c1',
    c2: 'border border-compiler-c2 text-compiler-c2',
    stub: 'border border-compiler-stub text-compiler-stub',
    aot: 'border border-compiler-aot text-compiler-aot',
};

const NEUTRAL_OUTLINE_CLASS = 'border text-muted-foreground';

export function visibleCompilerBadge(entry: CompilationTimelineEntry) {
    const compiler = compilerOf(entry);
    return compiler && !(entry.stale && compiler === 'STALE_TASK')
        ? classificationBadge(compiler, null)
        : null;
}

/** Pill classes + label for one classification value. */
export function classificationBadge(compiler: Compiler | null, kind: CompilationKind | null): ClassificationBadge {
    const {family, treatment, label, title} = resolve(compiler, kind);
    switch (treatment) {
        case 'tint':
            return {className: TINT_CLASSES[family!], label, title};
        case 'deep':
            return {className: DEEP_CLASSES[family!], label, title};
        case 'outline':
            return {className: family ? OUTLINE_CLASSES[family] : NEUTRAL_OUTLINE_CLASS, label, title};
        case 'muted':
            return {className: 'bg-compiler-unloaded/12 text-compiler-unloaded', label, title};
        case 'stale':
            return {className: 'bg-compiler-stale/12 text-compiler-stale', label, title};
        case 'plain':
            return {className: 'bg-muted/50 text-muted-foreground', label, title};
    }
}

/**
 * Pill classes + label for a compilation kind shown WITHOUT its compiler
 * (the name-cell kind chip). Kind-owned families keep their treatments.
 * OSR is family-less UNLESS the row's compiler is known: with a compiler
 * the chip mirrors the distribution's deep step of that family, so the
 * combined row treatment (base compiler badge + deep kind chip) encodes
 * the same (compiler, kind) pair the distribution encodes. Without a
 * compiler OSR gets the quiet unclassified neutral treatment.
 */
export function kindBadge(kind: CompilationKind, compiler?: Compiler | null): ClassificationBadge {
    if (compiler === 'STALE_TASK') {
        return classificationBadge('STALE_TASK', kind);
    }

    if (kind === 'OSR') {
        if (compiler === 'C1' || compiler === 'C2') {
            return {
                className: DEEP_CLASSES[compiler === 'C1' ? 'c1' : 'c2'],
                label: COMPILATION_KIND_LABELS.OSR,
                title: `${KIND_TITLES.OSR} (${COMPILER_LABELS[compiler]})`,
            };
        }
        return {
            className: NEUTRAL_OUTLINE_CLASS,
            label: COMPILATION_KIND_LABELS.OSR,
            title: KIND_TITLES.OSR,
        };
    }
    const {family, treatment, label, title} = resolve(null, kind);
    switch (treatment) {
        case 'tint':
            return {className: TINT_CLASSES[family!], label, title};
        case 'deep':
            return {className: DEEP_CLASSES[family!], label, title};
        case 'outline':
            return {className: family ? OUTLINE_CLASSES[family] : NEUTRAL_OUTLINE_CLASS, label, title};
        case 'muted':
            return {className: 'bg-compiler-unloaded/12 text-compiler-unloaded', label, title};
        case 'stale':
            return {className: 'bg-compiler-stale/12 text-compiler-stale', label, title};
        case 'plain':
            return {className: 'bg-muted/50 text-muted-foreground', label, title};
    }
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

/**
 * Timeline / distribution segment classes for one classification value:
 * family colors fill the event, deep-step kinds fill with the deep color,
 * outline kinds are hollow (full-strength border keeps the >= 3:1 graphic
 * contrast), states fill with their muted colors, and the unclassified
 * event stays the solid neutral the distribution bar always used.
 */
export function classificationEvent(compiler: Compiler | null, kind: CompilationKind | null): ClassificationEvent {
    const {family, treatment, label} = resolve(compiler, kind);
    switch (treatment) {
        case 'tint':
            return {className: EVENT_FILL_CLASSES[family!], label};
        case 'deep':
            return {className: EVENT_DEEP_CLASSES[family!], label};
        case 'outline':
            return {
                className: family ? EVENT_OUTLINE_CLASSES[family] : 'border border-muted-foreground',
                label,
            };
        case 'muted':
            return {className: 'bg-compiler-unloaded', label};
        case 'stale':
            return {className: 'bg-compiler-stale', label};
        case 'plain':
            return {className: 'bg-muted-foreground', label};
    }
}
