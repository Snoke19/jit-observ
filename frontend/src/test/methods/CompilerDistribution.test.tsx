import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {CompilerDistribution} from '@/features/workbench/methods/components/CompilerDistribution.tsx';
import type {CompilerCompilationCount} from '@/lib/api/types.ts';

function makeCounts(n: number): CompilerCompilationCount[] {
    return Array.from({length: n}, (_, i) => ({
        compiler: i % 2 === 0 ? 'C1' : 'C2',
        compilationKind: null,
    }));
}

describe('CompilerDistribution', () => {
    afterEach(cleanup);

    it('renders total count and inline segment labels when there are 5 or fewer segments', () => {
        const {container} = render(<CompilerDistribution compilerCounts={makeCounts(5)}/>);

        expect(screen.getByText('5 →')).not.toBeNull();
        expect(screen.getAllByText('C1')).toHaveLength(3);
        expect(screen.getAllByText('C2')).toHaveLength(2);

        const track = container.querySelector('.group') as HTMLElement;
        expect(track.style.getPropertyValue('--hover-expand')).toBe('3rem');
    });

    it('hides inline segment labels and increases --hover-expand when there are more than 5 segments', () => {
        const {container} = render(<CompilerDistribution compilerCounts={makeCounts(30)}/>);

        expect(screen.getByText('30 →')).not.toBeNull();
        expect(screen.queryByText('C1')).toBeNull();
        expect(screen.queryByText('C2')).toBeNull();

        const track = container.querySelector('.group') as HTMLElement;
        expect(track.style.getPropertyValue('--hover-expand')).toBe('13rem');
    });
});
