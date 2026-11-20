import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useMethodsQuery} from '@/features/workbench/methods/hooks/useMethodsQuery.ts';
import {seedMethod} from '@/test/methods/seeds.ts';
import type {CompiledMethod} from '@/lib/api/types.ts';

function names(methods: CompiledMethod[]): string[] {
    return methods.map((item) => item.methodName);
}

describe('useMethodsQuery', () => {
    it('sorts by the last compilation state c1 -> c2 -> unknown', () => {
        const {result} = renderHook(() => useMethodsQuery([
            seedMethod({methodName: 'unknown', lastCompiler: 'STALE_TASK'}),
            seedMethod({methodName: 'c2', lastCompiler: 'C2'}),
            seedMethod({methodName: 'c1', lastCompiler: 'C1'}),
        ]));

        act(() => result.current.toggleSort('compiler'));

        expect(names(result.current.visibleMethods)).toEqual(['c1', 'c2', 'unknown']);
    });

    it('sorts on the level shown in the table', () => {
        const high = seedMethod({methodName: 'high', lastLevel: 'LEVEL_4'});
        const low = seedMethod({methodName: 'low', lastLevel: 'LEVEL_1'});

        const {result} = renderHook(() => useMethodsQuery([high, low]));

        act(() => result.current.toggleSort('level'));
        expect(names(result.current.visibleMethods)).toEqual(['high', 'low']);
    });

    it('sorts each timestamp column by its own time', () => {
        // Names sort opposite to the timestamps, so the assertions cannot pass by the name fallback.
        const early = seedMethod({
            methodName: 'zzz',
            queuedSeconds: 1,
            compileStartSeconds: 2,
            methodEmitSeconds: 3,
        });
        const late = seedMethod({
            methodName: 'aaa',
            queuedSeconds: 4,
            compileStartSeconds: 5,
            methodEmitSeconds: 6,
        });

        const {result} = renderHook(() => useMethodsQuery([late, early]));

        act(() => result.current.toggleSort('queued'));
        expect(names(result.current.visibleMethods)).toEqual(['zzz', 'aaa']);

        act(() => result.current.toggleSort('compile_start'));
        expect(names(result.current.visibleMethods)).toEqual(['aaa', 'zzz']);

        act(() => result.current.toggleSort('nmethod_emit'));
        expect(names(result.current.visibleMethods)).toEqual(['aaa', 'zzz']);
    });

    it('filters on method name, signature, kind, compiler and level', () => {
        const alpha = seedMethod({
            methodName: 'alpha',
            signature: 'com.demo.Alpha',
            lastCompilationKind: 'OSR',
            lastCompiler: 'C1',
            lastLevel: 'LEVEL_3',
        });
        const beta = seedMethod({
            methodName: 'beta',
            signature: 'com.demo.Beta',
            lastCompilationKind: 'UNLOADED',
            lastCompiler: 'C2',
            lastLevel: 'LEVEL_4',
        });
        const gamma = seedMethod({
            methodName: 'gamma',
            signature: 'com.demo.Gamma',
            compilerCounts: [
                {compiler: 'C2', compilationKind: 'OSR'},
                {compiler: 'C2', compilationKind: null},
            ],
        });

        const {result} = renderHook(() => useMethodsQuery([alpha, beta, gamma]));

        act(() => result.current.setQuery('alpha'));
        expect(names(result.current.visibleMethods)).toEqual(['alpha']);

        act(() => result.current.setQuery('com.demo.Beta'));
        expect(names(result.current.visibleMethods)).toEqual(['beta']);

        act(() => result.current.setQuery('unloaded'));
        expect(names(result.current.visibleMethods)).toEqual(['beta']);

        act(() => result.current.setQuery('c1'));
        expect(names(result.current.visibleMethods)).toEqual(['alpha']);

        act(() => result.current.setQuery('l3'));
        expect(names(result.current.visibleMethods)).toEqual(['alpha']);

        // Only the last compilation is searched: gamma's earlier OSR attempt does not match.
        act(() => result.current.setQuery('osr'));
        expect(names(result.current.visibleMethods)).toEqual(['alpha']);
    });
});
