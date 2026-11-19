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

function names(summaries: MethodSummary[]): string[] {
    return summaries.map((item) => item.method.methodName);
}

describe('useMethodsQuery', () => {
    it('sorts by the last compilation state c1 -> c2 -> unknown', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('unknown', 'UNKNOWN'),
            summary('c2', 'C2'),
            summary('c1', 'C1'),
        ]));

        act(() => result.current.toggleSort('compiler'));

        expect(names(result.current.visibleSummaries)).toEqual(['c1', 'c2', 'unknown']);
    });

    it('sorts by compile id numerically', () => {
        const nine = summarizeMethod(seedMethod({methodName: 'nine', compileId: '9'}));
        const ten = summarizeMethod(seedMethod({methodName: 'ten', compileId: '10'}));

        const {result} = renderHook(() => useMethodsQuery([ten, nine]));

        act(() => result.current.toggleSort('compileId'));

        expect(names(result.current.visibleSummaries)).toEqual(['nine', 'ten']);
    });

    it('sorts each timestamp column by its own time', () => {
        // Names sort opposite to the timestamps, so the assertions cannot pass by the name fallback.
        const early = summarizeMethod(seedMethod({
            methodName: 'zzz',
            queuedSeconds: 1,
            compileStartSeconds: 2,
            methodEmitSeconds: 3,
        }));
        const late = summarizeMethod(seedMethod({
            methodName: 'aaa',
            queuedSeconds: 4,
            compileStartSeconds: 5,
            methodEmitSeconds: 6,
        }));

        const {result} = renderHook(() => useMethodsQuery([late, early]));

        act(() => result.current.toggleSort('queued'));
        expect(names(result.current.visibleSummaries)).toEqual(['zzz', 'aaa']);

        act(() => result.current.toggleSort('compile_start'));
        expect(names(result.current.visibleSummaries)).toEqual(['aaa', 'zzz']);

        act(() => result.current.toggleSort('nmethod_emit'));
        expect(names(result.current.visibleSummaries)).toEqual(['aaa', 'zzz']);
    });

    it('filters on the last compilation kind label in the search field', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('onstack', 'C2', true),
            summarizeMethod(seedMethod({methodName: 'native', lastCompilationKind: 'C2N'})),
            summary('plain', 'C2'),
        ]));

        act(() => result.current.setQuery('native wrapper'));
        expect(names(result.current.visibleSummaries)).toEqual(['native']);

        act(() => result.current.setQuery('osr'));
        expect(names(result.current.visibleSummaries)).toEqual(['onstack']);
    });

    it('filters on the same last compilation state the table shows', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('a', 'C1'),
            summary('b', 'C2'),
        ]));

        act(() => result.current.setCompiler('c2'));

        expect(names(result.current.visibleSummaries)).toEqual(['b']);
    });

    it('narrows to methods with an on-stack replacement when OSR is the selected compiler', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('plain', 'C2'),
            summary('osr', 'C2', true),
        ]));

        act(() => result.current.setCompiler('osr'));

        expect(names(result.current.visibleSummaries)).toEqual(['osr']);
    });
});
