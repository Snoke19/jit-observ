import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useMethodsQuery} from '@/features/workbench/methods/hooks/useMethodsQuery.ts';
import {type CompilerKey, type MethodSummary, summarizeMethod} from '@/features/workbench/methods/method-summary.ts';
import {seedMethod} from '@/test/methods/seeds.ts';
import type {Compiler} from '@/lib/api/types.ts';

function summary(methodName: string, lastCompiler: CompilerKey, hasOsr = false): MethodSummary {
    const compiler = lastCompiler.toUpperCase() as Compiler;
    return summarizeMethod(seedMethod({
        methodName,
        lastCompiler: compiler,
        lastCompilationKind: hasOsr ? 'OSR' : 'NORMAL',
    }));
}

describe('useMethodsQuery', () => {
    it('sorts by the last compilation state c1 -> c2 -> c2n -> unknown', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('unknown', 'UNKNOWN'),
            summary('c2', 'C2'),
            summary('c1', 'C1'),
            summary('c2n', 'C2N'),
        ]));

        act(() => result.current.toggleSort('compiler'));

        expect(result.current.visibleSummaries.map((item) => item.method.methodName))
            .toEqual(['c1', 'c2', 'c2n', 'unknown']);
    });

    it('filters on the same last compilation state the table shows', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('a', 'C1'),
            summary('b', 'C2'),
        ]));

        act(() => result.current.setCompiler('c2'));

        expect(result.current.visibleSummaries.map((item) => item.method.methodName)).toEqual(['b']);
    });

    it('narrows to methods with an on-stack replacement when OSR is the selected compiler', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('plain', 'C2'),
            summary('osr', 'C2', true),
        ]));

        act(() => result.current.setCompiler('osr'));

        expect(result.current.visibleSummaries.map((item) => item.method.methodName)).toEqual(['osr']);
    });

    it('leaves methods with a real compilation out of the C2N filter', () => {
        const compiled = summary('compiled', 'C1');
        const stubOnly = summary('stub', 'C2N');

        const {result} = renderHook(() => useMethodsQuery([compiled, stubOnly]));

        act(() => result.current.setCompiler('c2n'));

        expect(result.current.visibleSummaries.map((item) => item.method.methodName)).toEqual(['stub']);
    });
});
