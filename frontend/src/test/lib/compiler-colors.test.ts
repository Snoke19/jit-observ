import {describe, expect, it} from 'vitest';
import {classificationBadge, classificationEvent, kindBadge} from '@/lib/compiler-colors.ts';

/**
 * Pins the classification mapping: every valid (compiler, kind) pair and
 * the special cases must resolve to the intended family treatment. The
 * domain rules come from the backend (`Compiler.classify` — stale tasks
 * never emit, so never carry a kind — and `CompilationKind.from` — kinds
 * come from the nmethod record) and were confirmed against a real parsed
 * log where C2N/CNT nmethods carry no compiler attribute.
 */
describe('classificationBadge', () => {
    it('renders plain C1 and C2 as their family tints', () => {
        expect(classificationBadge('C1', null)).toEqual({
            className: 'bg-compiler-c1/10 text-compiler-c1',
            label: 'C1',
            title: 'Compiled by the C1 compiler',
        });
        expect(classificationBadge('C2', null)).toEqual({
            className: 'bg-compiler-c2/10 text-compiler-c2',
            label: 'C2',
            title: 'Compiled by the C2 compiler',
        });
    });

    it('expresses OSR as the deep step of the compiling compiler family', () => {
        expect(classificationBadge('C1', 'OSR')).toEqual({
            className: 'bg-compiler-c1-deep/10 text-compiler-c1-deep',
            label: 'C1 OSR',
            title: 'On-stack replacement compilation (C1)',
        });
        expect(classificationBadge('C2', 'OSR')).toEqual({
            className: 'bg-compiler-c2-deep/10 text-compiler-c2-deep',
            label: 'C2 OSR',
            title: 'On-stack replacement compilation (C2)',
        });
    });

    it('keeps OSR unclassified when no compiler is known', () => {
        expect(classificationBadge(null, 'OSR').className).toBe('bg-muted/50 text-muted-foreground');
        expect(classificationBadge(null, 'OSR').label).toBe('N/A');
    });

    it('maps the runtime stub kinds to the stub family regardless of compiler', () => {
        expect(classificationBadge(null, 'C2N').className).toBe('bg-compiler-stub/10 text-compiler-stub');
        expect(classificationBadge(null, 'C2I').className).toBe('bg-compiler-stub-deep/10 text-compiler-stub-deep');
        expect(classificationBadge(null, 'CONTINUATION_NATIVE').className).toBe('border border-compiler-stub text-compiler-stub');
        // The backend can represent a compiler-attributed stub; the kind owns the color.
        expect(classificationBadge('C2', 'C2N').className).toBe('bg-compiler-stub/10 text-compiler-stub');
    });

    it('maps the AOT kinds to the AOT family regardless of compiler', () => {
        expect(classificationBadge(null, 'AOT').className).toBe('bg-compiler-aot/10 text-compiler-aot');
        expect(classificationBadge(null, 'AOT_PRELOAD').className).toBe('bg-compiler-aot-deep/10 text-compiler-aot-deep');
        expect(classificationBadge('C2', 'AOT_PRELOAD').className).toBe('bg-compiler-aot-deep/10 text-compiler-aot-deep');
    });

    it('gives UNLOADED the shared muted treatment even next to a compiler', () => {
        expect(classificationBadge(null, 'UNLOADED').className).toBe('bg-compiler-unloaded/12 text-compiler-unloaded');
        expect(classificationBadge('C2', 'UNLOADED').className).toBe('bg-compiler-unloaded/12 text-compiler-unloaded');
        expect(classificationBadge(null, 'UNLOADED').label).toBe('Unloaded');
    });

    it('gives UNKNOWN the shared neutral outline, never a family hue', () => {
        expect(classificationBadge(null, 'UNKNOWN').className).toBe('border border-muted-foreground text-muted-foreground');
        expect(classificationBadge('C1', 'UNKNOWN').className).toBe('border border-muted-foreground text-muted-foreground');
        expect(classificationBadge('C1', 'UNKNOWN').label).toBe('Unknown');
    });

    it('treats STALE_TASK as a lifecycle state without a kind', () => {
        expect(classificationBadge('STALE_TASK', null)).toEqual({
            className: 'bg-compiler-stale/12 text-compiler-stale',
            label: 'Stale',
            title: 'Stale task — queued compilation made obsolete before it emitted',
        });
    });

    it('keeps STALE_TASK a state even when defensively handed a kind', () => {
        expect(classificationBadge('STALE_TASK', 'OSR').className).toBe('bg-compiler-stale/12 text-compiler-stale');
        expect(classificationBadge('STALE_TASK', 'OSR').label).toBe('Stale');
        expect(classificationEvent('STALE_TASK', 'OSR').className).toBe('bg-compiler-stale');
    });

    it('renders the missing classification quietly', () => {
        expect(classificationBadge(null, null)).toEqual({
            className: 'bg-muted/50 text-muted-foreground',
            label: 'N/A',
            title: 'No compiler classification — queued only, failed, or unrecognized compiler',
        });
    });
});

describe('kindBadge', () => {
    it('keeps kind-owned families without a compiler context', () => {
        expect(kindBadge('C2N').className).toBe('bg-compiler-stub/10 text-compiler-stub');
        expect(kindBadge('C2I').className).toBe('bg-compiler-stub-deep/10 text-compiler-stub-deep');
        expect(kindBadge('CONTINUATION_NATIVE').className).toBe('border border-compiler-stub text-compiler-stub');
        expect(kindBadge('AOT').className).toBe('bg-compiler-aot/10 text-compiler-aot');
        expect(kindBadge('AOT_PRELOAD').className).toBe('bg-compiler-aot-deep/10 text-compiler-aot-deep');
        expect(kindBadge('UNLOADED').className).toBe('bg-compiler-unloaded/12 text-compiler-unloaded');
        expect(kindBadge('UNKNOWN').className).toBe('border border-muted-foreground text-muted-foreground');
    });

    it('gives OSR the deep step of the row compiler family, matching the distribution', () => {
        expect(kindBadge('OSR', 'C1').className).toBe('bg-compiler-c1-deep/10 text-compiler-c1-deep');
        expect(kindBadge('OSR', 'C1').label).toBe('OSR');
        expect(kindBadge('OSR', 'C1').title).toBe('On-stack replacement compilation (C1)');
        expect(kindBadge('OSR', 'C2').className).toBe('bg-compiler-c2-deep/10 text-compiler-c2-deep');
    });

    it('leaves OSR neutral without a compiler', () => {
        expect(kindBadge('OSR').className).toBe('border border-border/80 bg-muted/30 text-muted-foreground');
        expect(kindBadge('OSR', null).className).toBe('border border-border/80 bg-muted/30 text-muted-foreground');
        expect(kindBadge('OSR').label).toBe('OSR');
    });

    it('resolves a stale compiler to the stale state like the other entry points', () => {
        expect(kindBadge('C2N', 'STALE_TASK')).toEqual(classificationBadge('STALE_TASK', 'C2N'));
        expect(kindBadge('C2N', 'STALE_TASK').className).toBe('bg-compiler-stale/12 text-compiler-stale');
    });
});

describe('defensive STALE_TASK + kind consistency across all entry points', () => {
    for (const kind of ['C2N', 'C2I', 'OSR', 'AOT'] as const) {
        it(`resolves STALE_TASK + ${kind} to the stale state everywhere`, () => {
            const kindChip = kindBadge(kind, 'STALE_TASK');
            const badge = classificationBadge('STALE_TASK', kind);
            const event = classificationEvent('STALE_TASK', kind);

            expect(kindChip).toEqual(badge);
            expect(event.className).toBe('bg-compiler-stale');

            for (const className of [kindChip.className, badge.className, event.className]) {
                expect(className).toContain('compiler-stale');
                expect(className).not.toMatch(/compiler-(c1|c2|stub|aot)/);
            }
        });
    }
});

describe('classification labels (the single rule the distribution consumes)', () => {
    it('labels missing compiler, missing kind, and the mixed cases', () => {
        expect(classificationEvent(null, null).label).toBe('N/A');
        expect(classificationEvent('C1', null).label).toBe('C1');
        expect(classificationEvent('C2', null).label).toBe('C2');
        expect(classificationEvent(null, 'OSR').label).toBe('N/A');
        expect(classificationEvent('C1', 'OSR').label).toBe('C1 OSR');
        expect(classificationEvent('C2', 'OSR').label).toBe('C2 OSR');
    });

    it('labels STALE_TASK as a state', () => {
        expect(classificationEvent('STALE_TASK', null).label).toBe('Stale');
    });

    it('labels kind-owned families and shared treatments', () => {
        expect(classificationEvent(null, 'C2N').label).toBe('C2N');
        expect(classificationEvent(null, 'C2I').label).toBe('C2I');
        expect(classificationEvent(null, 'CONTINUATION_NATIVE').label).toBe('Continuation Native');
        expect(classificationEvent(null, 'AOT').label).toBe('AOT');
        expect(classificationEvent(null, 'AOT_PRELOAD').label).toBe('AOT Preload');
        expect(classificationEvent(null, 'UNLOADED').label).toBe('Unloaded');
        expect(classificationEvent(null, 'UNKNOWN').label).toBe('Unknown');
        expect(classificationEvent('C2', 'UNKNOWN').label).toBe('Unknown');
    });
});

describe('classificationEvent', () => {
    it('fills family events with the solid family color and deep kinds with the deep color', () => {
        expect(classificationEvent('C1', null).className).toBe('bg-compiler-c1');
        expect(classificationEvent('C2', null).className).toBe('bg-compiler-c2');
        expect(classificationEvent('C1', 'OSR').className).toBe('bg-compiler-c1-deep');
        expect(classificationEvent('C2', 'OSR').className).toBe('bg-compiler-c2-deep');
        expect(classificationEvent(null, 'C2N').className).toBe('bg-compiler-stub');
        expect(classificationEvent(null, 'C2I').className).toBe('bg-compiler-stub-deep');
        expect(classificationEvent(null, 'AOT').className).toBe('bg-compiler-aot');
        expect(classificationEvent(null, 'AOT_PRELOAD').className).toBe('bg-compiler-aot-deep');
    });

    it('renders outline kinds and states as hollow or solid marks', () => {
        expect(classificationEvent(null, 'CONTINUATION_NATIVE').className).toBe('border border-compiler-stub');
        expect(classificationEvent(null, 'UNKNOWN').className).toBe('border border-muted-foreground');
        expect(classificationEvent(null, 'UNLOADED').className).toBe('bg-compiler-unloaded');
        expect(classificationEvent('STALE_TASK', null).className).toBe('bg-compiler-stale');
        expect(classificationEvent(null, null).className).toBe('bg-muted-foreground');
    });

    it('keeps badge and event labels consistent', () => {
        for (const [compiler, kind, expected] of [
            ['C1', null, 'C1'],
            ['C2', 'OSR', 'C2 OSR'],
            [null, 'C2N', 'C2N'],
            [null, 'UNLOADED', 'Unloaded'],
            ['STALE_TASK', null, 'Stale'],
            [null, null, 'N/A'],
        ] as const) {
            expect(classificationEvent(compiler, kind).label).toBe(expected);
            expect(classificationBadge(compiler, kind).label).toBe(expected);
        }
    });
});
