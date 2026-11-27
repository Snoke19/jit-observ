import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodRow} from '@/features/workbench/methods/components/MethodRow.tsx';
import type {CompiledMethod} from '@/lib/api/types.ts';

function method(overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    return {
        methodId: 'method-7',
        compileId: '7',
        methodName: 'runLoop',
        signature: 'com.observe.demo.Worker',
        returnTypeName: 'void',
        paramTypeNames: [],
        lastCompiler: 'C1',
        lastCompilationKind: 'OSR',
        lastLevel: 'LEVEL_3',
        iicount: 15000,
        nativeSize: 1024,
        queuedSeconds: 1,
        compileStartSeconds: 1.5,
        methodEmitSeconds: 2,
        totalCompiles: 1,
        compilerCounts: [{compiler: 'C1', compilationKind: 'OSR'}],
        ...overrides,
    };
}

describe('MethodRow classification rendering', () => {
    afterEach(cleanup);

    it('renders OSR as the deep step of the compiler family in both badge and segment', () => {
        render(<MethodRow method={method()}/>);

        const compilerBadge = screen.getByText('C1');
        expect(compilerBadge.className).toContain('bg-compiler-c1/10');
        expect(compilerBadge.className).toContain('text-compiler-c1');

        const kindChip = screen.getByText('OSR');
        expect(kindChip.className).toContain('bg-compiler-c1-deep/10');
        expect(kindChip.className).toContain('text-compiler-c1-deep');
        expect(kindChip.getAttribute('title')).toBe('Last compilation kind: On-stack replacement compilation (C1)');

        expect(screen.getByText('C1 OSR').closest('div')!.className).toContain('bg-compiler-c1-deep');

        const levelChip = screen.getByText('L3');
        expect(levelChip.className).toContain('bg-level-3/10');
        expect(levelChip.className).toContain('text-level-3');
        expect(levelChip.className).not.toContain('compiler-');
        expect(levelChip.getAttribute('title')).toBe('Level 3 — C1, full profiling');
    });

    it('renders STALE_TASK as the state treatment in badge and segment', () => {
        render(<MethodRow method={method({
            lastCompiler: 'STALE_TASK',
            lastCompilationKind: null,
            lastLevel: null,
            compilerCounts: [{compiler: 'STALE_TASK', compilationKind: null}],
        })}/>);

        for (const stale of screen.getAllByText('Stale')) {
            const painted = stale.className.includes('compiler-stale')
                ? stale.className
                : stale.closest('div')!.className;
            expect(painted).toContain('compiler-stale');
            expect(painted).not.toContain('compiler-c1');
            expect(painted).not.toContain('compiler-c2');
        }
    });

    it('renders a compiler-less stub kind in the stub family and N/A for the compiler', () => {
        render(<MethodRow method={method({
            lastCompiler: null,
            lastCompilationKind: 'C2N',
            lastLevel: null,
            iicount: null,
            compilerCounts: [{compiler: null, compilationKind: 'C2N'}],
        })}/>);

        expect(screen.getAllByText('N/A').length).toBe(3);

        const levelFallback = screen.getAllByText('N/A')[1];
        expect(levelFallback.className).toContain('bg-muted/50');
        expect(levelFallback.getAttribute('title')).toBe('No compilation level recorded');

        const chipAndSegment = screen.getAllByText('C2N');
        expect(chipAndSegment.length).toBe(2);
        for (const el of chipAndSegment) {
            expect(el.className.includes('bg-compiler-stub/10') || el.closest('div')!.className.includes('bg-compiler-stub'))
                .toBe(true);
        }
    });
});
