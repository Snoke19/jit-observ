import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useMethodsQuery} from '@/features/workbench/methods/hooks/useMethodsQuery.ts';
import {type CompilerKey, type MethodSummary, summarizeMethod,} from '@/features/workbench/methods/method-summary.ts';
import {seedEntry, seedMethod} from '@/test/methods/seeds.ts';

function summary(memberName: string, lastCompiler: CompilerKey, hasOsr = false): MethodSummary {
    return summarizeMethod(seedMethod([
        seedEntry({
            compiler: lastCompiler === 'c1' || lastCompiler === 'c2' ? lastCompiler : null,
            c2n: lastCompiler === 'c2n',
            osr: hasOsr,
            compileKind: hasOsr ? 'osr' : 'normal',
        }),
    ], {memberName}))!;
}

describe('useMethodsQuery', () => {
    it('sorts by the last compilation state c1 -> c2 -> c2n -> unknown', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('unknown', 'unknown'),
            summary('c2', 'c2'),
            summary('c1', 'c1'),
            summary('c2n', 'c2n'),
        ]));

        act(() => result.current.toggleSort('compilation'));

        expect(result.current.visibleSummaries.map((item) => item.method.memberName))
            .toEqual(['c1', 'c2', 'c2n', 'unknown']);
    });

    it('filters on the same last compilation state the table shows', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('a', 'c1'),
            summary('b', 'c2'),
        ]));

        act(() => result.current.setCompiler('c2'));

        expect(result.current.visibleSummaries.map((item) => item.method.memberName)).toEqual(['b']);
    });

    it('narrows to methods with an on-stack replacement when OSR is the selected compiler', () => {
        const {result} = renderHook(() => useMethodsQuery([
            summary('plain', 'c2'),
            summary('osr', 'c2', true),
        ]));

        act(() => result.current.setCompiler('osr'));

        expect(result.current.visibleSummaries.map((item) => item.method.memberName)).toEqual(['osr']);
    });

    it('leaves methods with a real compilation out of the C2N filter', () => {
        const compiledThenStub = summarizeMethod(seedMethod([
            seedEntry({compiler: 'c1'}),
            seedEntry({compiler: 'c1', compileKind: 'c2n', c2n: true, queuedSeconds: 9}),
        ], {memberName: 'compiled'}))!;
        const stubOnly = summarizeMethod(seedMethod([
            seedEntry({compiler: 'c1', compileKind: 'c2n', c2n: true}),
        ], {memberName: 'stub'}))!;

        const {result} = renderHook(() => useMethodsQuery([compiledThenStub, stubOnly]));

        act(() => result.current.setCompiler('c2n'));

        expect(result.current.visibleSummaries.map((item) => item.method.memberName)).toEqual(['stub']);
    });
});
