import {useCallback, useMemo, useState} from 'react';
import {type CompilerKey, type MethodSummary,} from '../method-summary.ts';

export type SortKey = 'method' | 'execution' | 'compilation' | 'comp' | 'c1' | 'c2' | 'deopt';
type SortDirection = 'asc' | 'desc';
export type SortState = { key: SortKey; direction: SortDirection };
export type CompilerFilter = 'all' | CompilerKey | 'osr';

const COMPILER_ORDER: Record<CompilerKey, number> = {c1: 0, c2: 1, c2n: 2, unknown: 3};

const DEFAULT_DIRECTION: Record<SortKey, SortDirection> = {
    method: 'asc',
    execution: 'desc',
    compilation: 'asc',
    comp: 'desc',
    c1: 'desc',
    c2: 'desc',
    deopt: 'desc',
};

function compareNames(a: MethodSummary, b: MethodSummary): number {
    const aClass = a.method.classSignature ?? '';
    const bClass = b.method.classSignature ?? '';
    return aClass.localeCompare(bClass) || a.method.memberSignature.localeCompare(b.method.memberSignature);
}

function nullPosition(a: number | null, b: number | null): number {
    if (a === null && b === null) return 0;
    if (a === null) return 1;
    if (b === null) return -1;
    return 0;
}

export function useMethodsQuery(summaries: MethodSummary[]) {
    const [query, setQuery] = useState('');
    const [compiler, setCompiler] = useState<CompilerFilter>('all');
    const [sort, setSort] = useState<SortState>({key: 'execution', direction: 'desc'});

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

            return !(compiler !== 'all' && (compiler === 'osr' ? !summary.hasOsr : summary.lastCompiler !== compiler));
        });

        const direction = sort.direction === 'asc' ? 1 : -1;

        return [...filtered].sort((a, b) => {
            let comparison: number;

            switch (sort.key) {
                case 'method':
                    comparison = compareNames(a, b) * direction;
                    break;
                case 'execution':
                    comparison = nullPosition(a.executions, b.executions) || (a.executions! - b.executions!) * direction;
                    break;
                case 'compilation':
                    comparison = (COMPILER_ORDER[a.lastCompiler] - COMPILER_ORDER[b.lastCompiler]) * direction;
                    break;
                case 'comp':
                    comparison = (a.compilations - b.compilations) * direction;
                    break;
                case 'c1':
                    comparison = (a.c1Count - b.c1Count) * direction;
                    break;
                case 'c2':
                    comparison = (a.c2Count - b.c2Count) * direction;
                    break;
                case 'deopt':
                    comparison = (a.deoptCount - b.deoptCount) * direction;
                    break;
            }

            return comparison || compareNames(a, b);
        });
    }, [summaries, query, compiler, sort]);

    return {
        query,
        setQuery,
        compiler,
        setCompiler,
        sort,
        toggleSort,
        visibleSummaries,
    };
}
