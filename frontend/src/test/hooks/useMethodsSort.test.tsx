import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useMethodsSort} from '@/features/workbench/methods/hooks/useMethodsSort.ts';
import {seedMethod} from '@/test/features/methods/seeds.ts';

function names(methods: { methodName: string }[]): string[] {
    return methods.map((item) => item.methodName);
}

describe('useMethodsSort', () => {
    it('sorts by the last compilation state c1 -> c2 -> unknown', () => {
        const {result} = renderHook(() => useMethodsSort([
            seedMethod({methodName: 'unknown', lastCompiler: 'STALE_TASK'}),
            seedMethod({methodName: 'c2', lastCompiler: 'C2'}),
            seedMethod({methodName: 'c1', lastCompiler: 'C1'}),
        ]));

        act(() => result.current.toggleSort('compiler'));

        expect(names(result.current.sortedMethods)).toEqual(['c1', 'c2', 'unknown']);
    });

    it('sorts on the level shown in the table', () => {
        const high = seedMethod({methodName: 'high', lastLevel: 'LEVEL_4'});
        const low = seedMethod({methodName: 'low', lastLevel: 'LEVEL_1'});

        const {result} = renderHook(() => useMethodsSort([high, low]));

        act(() => result.current.toggleSort('level'));
        expect(names(result.current.sortedMethods)).toEqual(['high', 'low']);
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

        const {result} = renderHook(() => useMethodsSort([late, early]));

        act(() => result.current.toggleSort('queued'));
        expect(names(result.current.sortedMethods)).toEqual(['zzz', 'aaa']);

        act(() => result.current.toggleSort('compile_start'));
        expect(names(result.current.sortedMethods)).toEqual(['aaa', 'zzz']);

        act(() => result.current.toggleSort('nmethod_emit'));
        expect(names(result.current.sortedMethods)).toEqual(['aaa', 'zzz']);
    });
});
