import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodsStats} from '@/features/workbench/methods/components/MethodsStats.tsx';
import type {CompiledMethodsReport} from '@/lib/api/types.ts';

function report(overrides: Partial<CompiledMethodsReport> = {}): CompiledMethodsReport {
    return {
        compiledMemberCount: 3,
        compilationCount: 5,
        emittedCount: 4,
        failedCount: 1,
        compilersCount: {C1: 2, C2: 1},
        compilationKindsCount: {C2N: 1, OSR: 1, AOT: 2},
        levelsCount: {LEVEL_4: 3},
        nativeBytesKnown: 512,
        methods: [],
        ...overrides,
    };
}

/**
 * The aggregate stat chips must draw their colors from the central
 * classification mapping so they render like the row badges for the same
 * domain value — never from success/warning/chart hues, which belong to
 * session health and the line-distribution chart.
 */
describe('MethodsStats', () => {
    afterEach(cleanup);

    it('renders classification chips with the central mapping classes', () => {
        render(<MethodsStats report={report()}/>);

        const chips = ['C1', 'C2', 'C2N', 'OSR', 'AOT', 'L4'].map((label) => {
            const chip = screen.getByText(new RegExp(` ${label}$`)).closest('div');
            expect(chip).not.toBeNull();
            return chip!.className;
        });

        expect(chips[0]).toContain('bg-compiler-c1/10');
        expect(chips[0]).toContain('text-compiler-c1');
        expect(chips[1]).toContain('bg-compiler-c2/10');
        expect(chips[1]).toContain('text-compiler-c2');
        expect(chips[2]).toContain('bg-compiler-stub/10');
        expect(chips[3]).toContain('inline-flex w-fit shrink-0 rounded-md px-2 py-1 border text-muted-foreground');
        expect(chips[4]).toContain('bg-compiler-aot/10');
        expect(chips[5]).toContain('bg-level-4/10');
    });

    it('keeps semantic hues out of the classification chips', () => {
        const {container} = render(<MethodsStats report={report()}/>);

        expect(container.innerHTML).not.toContain('bg-success');
        expect(container.innerHTML).not.toContain('bg-warning');
        expect(container.innerHTML).not.toContain('bg-info');
        expect(container.innerHTML).not.toContain('bg-chart-');
    });

    it('sizes classification chips independently and wraps them naturally', () => {
        render(<MethodsStats report={report()}/>);

        const classifications = screen.getByLabelText('Compilation classifications');
        expect(classifications.className).toContain('flex');
        expect(classifications.className).toContain('flex-wrap');

        const c1Chip = screen.getByText(/ C1$/).closest('div');
        expect(c1Chip?.className).toContain('w-fit');
        expect(c1Chip?.className).toContain('shrink-0');
    });

    it('marks failed compilations destructive only when they exist', () => {
        const {rerender} = render(<MethodsStats report={report({failedCount: 0})}/>);
        expect(screen.getByText('0').className).not.toContain('text-destructive');

        rerender(<MethodsStats report={report({failedCount: 2})}/>);
        expect(screen.getByText('2').className).toContain('text-destructive');
    });
});
