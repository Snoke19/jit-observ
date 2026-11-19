import {useCallback, useMemo, useState} from 'react';
import {COMPILATION_KIND_LABELS, type CompilerKey, type MethodSummary} from '../method-summary.ts';

export type SortKey =
    | 'compileId'
    | 'method'
    | 'compiler'
    | 'level'
    | 'iicount'
    | 'comp'
    | 'native_size'
    | 'queued'
    | 'compile_start'
    | 'nmethod_emit';

type SortDirection = 'asc' | 'desc';
export type SortState = { key: SortKey; direction: SortDirection };
export type CompilerFilter = 'all' | CompilerKey | 'osr' | 'OSR';

const DEFAULT_DIRECTION: Record<SortKey, SortDirection> = {
    compileId: 'asc',
    method: 'asc',
    compiler: 'asc',
    level: 'desc',
    iicount: 'desc',
    comp: 'desc',
    native_size: 'desc',
    queued: 'asc',
    compile_start: 'desc',
    nmethod_emit: 'desc',
};

function compilerRank(compiler: string): number {
    const key = compiler.toUpperCase();
    if (key === 'C1') return 0;
    if (key === 'C2') return 1;
    return 2;
}

function levelRank(level: string | null): number | null {
    if (!level) return null;
    const match = level.match(/\d+/);
    return match ? parseInt(match[0], 10) : null;
}

function compareNames(a: MethodSummary, b: MethodSummary): number {
    const aClass = a.method.signature ?? '';
    const bClass = b.method.signature ?? '';
    return aClass.localeCompare(bClass) || a.method.methodName.localeCompare(b.method.methodName);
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
    const [sort, setSort] = useState<SortState>({key: 'iicount', direction: 'desc'});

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
                const haystack = [
                    summary.method.methodName,
                    summary.method.signature ?? '',
                    summary.method.lastCompilationKind,
                    COMPILATION_KIND_LABELS[summary.method.lastCompilationKind],
                ].join(' ').toLowerCase();
                if (!haystack.includes(needle)) {
                    return false;
                }
            }

            if (compiler === 'all') return true;
            if (compiler.toLowerCase() === 'osr') return summary.hasOsr;
            return summary.lastCompiler.toLowerCase() === compiler.toLowerCase();
        });

        const direction = sort.direction === 'asc' ? 1 : -1;

        return [...filtered].sort((a, b) => {
            let comparison = 0;

            switch (sort.key) {
                case 'compileId':
                    comparison = (a.method.compileId ?? '').localeCompare(b.method.compileId ?? '', undefined, {numeric: true}) * direction;
                    break;
                case 'method':
                    comparison = compareNames(a, b) * direction;
                    break;
                case 'compiler':
                    comparison = (compilerRank(a.lastCompiler) - compilerRank(b.lastCompiler)) * direction;
                    break;
                case 'level': {
                    const aL = levelRank(a.lastLevel);
                    const bL = levelRank(b.lastLevel);
                    comparison = nullPosition(aL, bL) || (aL! - bL!) * direction;
                    break;
                }
                case 'iicount':
                    comparison = nullPosition(a.executions, b.executions) || (a.executions! - b.executions!) * direction;
                    break;
                case 'comp':
                    comparison = (a.compilations - b.compilations) * direction;
                    break;
                case 'native_size':
                    comparison = nullPosition(a.method.nativeSize, b.method.nativeSize)
                        || ((a.method.nativeSize ?? 0) - (b.method.nativeSize ?? 0)) * direction;
                    break;
                case 'queued':
                    comparison = nullPosition(a.method.queuedSeconds, b.method.queuedSeconds)
                        || ((a.method.queuedSeconds ?? 0) - (b.method.queuedSeconds ?? 0)) * direction;
                    break;
                case 'compile_start':
                    comparison = nullPosition(a.method.compileStartSeconds, b.method.compileStartSeconds)
                        || ((a.method.compileStartSeconds ?? 0) - (b.method.compileStartSeconds ?? 0)) * direction;
                    break;
                case 'nmethod_emit':
                    comparison = nullPosition(a.method.methodEmitSeconds, b.method.methodEmitSeconds)
                        || ((a.method.methodEmitSeconds ?? 0) - (b.method.methodEmitSeconds ?? 0)) * direction;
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
