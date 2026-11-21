import {useCallback, useMemo, useState} from 'react';
import type {CompiledMethod} from '@/lib/api/types.ts';
import {type Compiler} from '@/lib/api/types/compiler.ts';
import {type Level} from '@/lib/api/types/level.ts';

type SortDirection = 'asc' | 'desc';
const DEFAULT_DIRECTION = {
    compileId: 'asc', method: 'asc', compiler: 'asc', level: 'desc', iicount: 'desc',
    comp: 'desc', native_size: 'desc', queued: 'asc', compile_start: 'desc', nmethod_emit: 'desc',
} as const satisfies Record<string, SortDirection>;
export type SortKey = keyof typeof DEFAULT_DIRECTION;
export type SortState = { key: SortKey; direction: SortDirection };

const compilerRank: Record<Compiler, number> = {C1: 0, C2: 1, STALE_TASK: 2};
const levelRank: Record<Level, number> = {LEVEL_0: 0, LEVEL_1: 1, LEVEL_2: 2, LEVEL_3: 3, LEVEL_4: 4};

function compareNames(a: CompiledMethod, b: CompiledMethod): number {
    return (a.signature ?? '').localeCompare(b.signature ?? '')
        || a.methodName.localeCompare(b.methodName);
}

function compareNumbers(a: number | null, b: number | null, direction: number): number {
    if (a === null) return b === null ? 0 : 1;
    if (b === null) return -1;
    return (a - b) * direction;
}

function numericValue(method: CompiledMethod, key: Exclude<SortKey, 'compileId' | 'method'>): number | null {
    switch (key) {
        case 'compiler':
            return method.lastCompiler === null ? null : compilerRank[method.lastCompiler];
        case 'level':
            return method.lastLevel === null ? null : levelRank[method.lastLevel];
        case 'iicount':
            return method.iicount;
        case 'comp':
            return method.totalCompiles;
        case 'native_size':
            return method.nativeSize;
        case 'queued':
            return method.queuedSeconds;
        case 'compile_start':
            return method.compileStartSeconds;
        case 'nmethod_emit':
            return method.methodEmitSeconds;
    }
}

export function useMethodsSort(methods: readonly CompiledMethod[]) {
    const [sort, setSort] = useState<SortState>({key: 'iicount', direction: 'desc'});
    const toggleSort = useCallback((key: SortKey) => {
        setSort(previous => ({
            key, direction: previous.key === key
                ? (previous.direction === 'asc' ? 'desc' : 'asc') : DEFAULT_DIRECTION[key]
        }));
    }, []);

    const sortedMethods = useMemo(() => {
        const direction = sort.direction === 'asc' ? 1 : -1;

        return [...methods].sort((a, b) => {
            let comparison: number;
            if (sort.key === 'method') {
                comparison = compareNames(a, b) * direction;
            } else if (sort.key === 'compileId') {
                comparison = (a.compileId ?? '').localeCompare(b.compileId ?? '', undefined, {numeric: true}) * direction;
            } else {
                comparison = compareNumbers(numericValue(a, sort.key), numericValue(b, sort.key), direction);
            }
            return comparison || compareNames(a, b);
        });
    }, [methods, sort]);

    return {sort, toggleSort, sortedMethods};
}
