import {useCallback, useMemo, useState} from 'react';
import {type CompilerKey, type MethodStatus, type MethodSummary,} from '../method-summary.ts';

export type SortKey = 'method' | 'compiler' | 'level' | 'attempts' | 'nativeSize' | 'lastEmit' | 'status';
export type SortDirection = 'asc' | 'desc';
export type SortState = { key: SortKey; direction: SortDirection };
export type CompilerFilter = 'all' | CompilerKey;
export type LevelFilter = 'all' | number;
export type StatusFilter = 'all' | MethodStatus;

const COMPILER_ORDER: Record<CompilerKey, number> = {c1: 0, c2: 1, c2n: 2, unknown: 3};
const STATUS_ORDER: Record<MethodStatus, number> = {
    emitted: 0,
    invalidated: 1,
    deoptimized: 2,
    failed: 3,
    unfinished: 4,
    'not-emitted': 5,
};

const DEFAULT_DIRECTION: Record<SortKey, SortDirection> = {
    method: 'asc',
    compiler: 'asc',
    level: 'desc',
    attempts: 'desc',
    nativeSize: 'desc',
    lastEmit: 'desc',
    status: 'asc',
};

function compareNames(a: MethodSummary, b: MethodSummary): number {
    const aClass = a.method.classSignature ?? '';
    const bClass = b.method.classSignature ?? '';
    return aClass.localeCompare(bClass) || a.method.memberSignature.localeCompare(b.method.memberSignature);
}

/** Orders unknown (null) values after known ones, independent of direction. */
function nullPosition(a: number | null, b: number | null): number {
    if (a === null && b === null) return 0;
    if (a === null) return 1;
    if (b === null) return -1;
    return 0;
}

/**
 * Search, filters and column sorting over the derived method summaries.
 * The default order (attempts descending, then class/member) surfaces the
 * most-recompiled methods first.
 */
export function useMethodsQuery(summaries: MethodSummary[]) {
    const [query, setQuery] = useState('');
    const [compiler, setCompiler] = useState<CompilerFilter>('all');
    const [level, setLevel] = useState<LevelFilter>('all');
    const [status, setStatus] = useState<StatusFilter>('all');
    const [sort, setSort] = useState<SortState>({key: 'attempts', direction: 'desc'});

    const toggleSort = useCallback((key: SortKey) => {
        setSort((previous) =>
            previous.key === key
                ? {key, direction: previous.direction === 'asc' ? 'desc' : 'asc'}
                : {key, direction: DEFAULT_DIRECTION[key]},
        );
    }, []);

    const visibleSummaries = useMemo(() => {
        const needle = query.trim().toLowerCase();
        const filtered = summaries.filter((summary) => {
            if (needle) {
                const haystack =
                    `${summary.method.memberSignature} ${summary.method.classSignature ?? ''}`.toLowerCase();
                if (!haystack.includes(needle)) {
                    return false;
                }
            }

            if (compiler !== 'all' && summary.compiler !== compiler) {
                return false;
            }

            if (level !== 'all' && summary.level !== level) {
                return false;
            }

            if (status !== 'all' && summary.status !== status) {
                return false;
            }

            return true;
        });

        const direction = sort.direction === 'asc' ? 1 : -1;

        return [...filtered].sort((a, b) => {
            let comparison: number;

            switch (sort.key) {
                case 'method':
                    comparison = compareNames(a, b) * direction;
                    break;
                case 'compiler':
                    comparison = (COMPILER_ORDER[a.compiler] - COMPILER_ORDER[b.compiler]) * direction;
                    break;
                case 'level':
                    comparison = nullPosition(a.level, b.level) || (a.level! - b.level!) * direction;
                    break;
                case 'attempts':
                    comparison = (a.attempts - b.attempts) * direction;
                    break;
                case 'nativeSize':
                    comparison = nullPosition(a.nativeSize, b.nativeSize) || (a.nativeSize! - b.nativeSize!) * direction;
                    break;
                case 'lastEmit':
                    comparison = nullPosition(a.lastEmitSeconds, b.lastEmitSeconds) || (a.lastEmitSeconds! - b.lastEmitSeconds!) * direction;
                    break;
                case 'status':
                    comparison = (STATUS_ORDER[a.status] - STATUS_ORDER[b.status]) * direction;
                    break;
            }

            // Class/member name is the deterministic tiebreaker for every column.
            return comparison || compareNames(a, b);
        });
    }, [summaries, query, compiler, level, status, sort]);

    return {
        query,
        setQuery,
        compiler,
        setCompiler,
        level,
        setLevel,
        status,
        setStatus,
        sort,
        toggleSort,
        visibleSummaries,
    };
}
