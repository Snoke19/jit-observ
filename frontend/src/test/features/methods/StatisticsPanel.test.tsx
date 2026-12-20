import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {StatisticsPanel} from '@/features/workbench/methods/components/StatisticsPanel.tsx';
import type {CompiledMethodsStatistics} from '@/lib/api/types.ts';

function statistics(overrides: Partial<CompiledMethodsStatistics> = {}): CompiledMethodsStatistics {
    return {
        compiledMemberCount: 3,
        compilationCount: 5,
        emittedCount: 4,
        failedCount: 1,
        staleCount: 1,
        compilersCount: {C1: 2, C2: 1},
        compilationKindsCount: {C2N: 1, OSR: 1, AOT: 2},
        levelsCount: {LEVEL_4: 3},
        nativeBytesKnown: 512,
        ...overrides,
    };
}

/**
 * The aggregate stat chips must draw their colors from the central
 * classification mapping so they render like the row badges for the same
 * domain value — never from success/warning/chart hues, which belong to
 * session health and the line-distribution chart.
 */
describe('StatisticsPanel', () => {
    afterEach(cleanup);

    it('renders session-wide statistics and classification chips with the central mapping classes', () => {
        render(<StatisticsPanel statistics={statistics()}/>);

        expect(screen.queryByText('This page')).toBeNull();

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
        const {container} = render(<StatisticsPanel statistics={statistics()}/>);

        expect(container.innerHTML).not.toContain('bg-success');
        expect(container.innerHTML).not.toContain('bg-warning');
        expect(container.innerHTML).not.toContain('bg-info');
        expect(container.innerHTML).not.toContain('bg-chart-');
    });

    it('wraps the primary stats on narrow screens and lets wrapped chips grow the panel', () => {
        const {container} = render(<StatisticsPanel statistics={statistics()}/>);

        const panel = container.firstElementChild;
        expect(panel?.className).not.toContain('overflow-hidden');
        expect(panel?.className).not.toContain('lg:h-');

        const stats = screen.getByText('Compiled methods').closest('div')?.parentElement;
        expect(stats?.className).toContain('grid-cols-2');
        expect(stats?.className).toContain('sm:grid-cols-3');
        expect(stats?.className).toContain('xl:grid-cols-5');
    });

    it('marks failed compilations destructive only when they exist', () => {
        const {rerender} = render(<StatisticsPanel statistics={statistics({failedCount: 0})}/>);
        expect(screen.getByText('0').className).not.toContain('text-destructive');

        rerender(<StatisticsPanel statistics={statistics({failedCount: 2})}/>);
        expect(screen.getByText('2').className).toContain('text-destructive');
    });

    it('reports stale attempts separately from failed attempts', () => {
        const valueOf = (label: string) => screen.getByText(label).previousElementSibling as HTMLElement;

        const {rerender} = render(<StatisticsPanel statistics={statistics({failedCount: 0, staleCount: 2})}/>);
        expect(valueOf('Failed compilations').textContent).toBe('0');
        expect(valueOf('Stale compilations').textContent).toBe('2');
        expect(valueOf('Stale compilations').className).toContain('text-compiler-stale');

        rerender(<StatisticsPanel statistics={statistics({failedCount: 1, staleCount: 0})}/>);
        expect(valueOf('Stale compilations').className).not.toContain('text-compiler-stale');
    });
});
