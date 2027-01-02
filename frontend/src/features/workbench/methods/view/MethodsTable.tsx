import {cn} from 'cn';
import {ArrowDown, ArrowUp} from 'lucide-react';
import {useLocation, useSearchParams} from 'react-router';
import type {CompiledMethod, CompilerCompilationCount} from '@/lib/api/types.ts';
import type {CompiledMethodSortKey} from '@/lib/api/methods.ts';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName,
} from '@/components/common/table/table-styles.ts';
import {Pagination} from '@/components/common/Pagination.tsx';
import type {PaginationControls} from "@/hooks/usePagination.ts";
import {type CSSProperties, memo} from "react";
import {useTableRowNavigation} from "@/hooks/useTableRowNavigation.ts";
import {classificationEvent} from "@/lib/colors/compiler-colors.ts";
import {ClassificationBadge} from "@/components/common/ClassificationBadge.tsx";
import {formatBytes, formatCount, formatMillis} from "@/lib/format.ts";
import {MethodSignatureDisplay} from "@/components/common/MethodSignatureDisplay.tsx";
import {parsePackageTokens} from "../hooks/useMethodsFilterParams.ts";
import {parseMethodsSort, toggleMethodsSort} from '../methodsSort.ts';
import {MethodsFilterInput} from './MethodsFilterInput.tsx';
import {levelBadge} from "@/lib/badge/level-badge.ts";
import {classificationBadge, kindBadge} from "@/lib/badge/compiler-badges.ts";

const COLUMNS: { key: CompiledMethodSortKey; label: string; width?: string }[] = [
    {key: 'compileId', label: 'Compile Id'},
    {key: 'method', label: 'Method', width: 'min-w-80 w-90'},
    {key: 'compiler', label: 'Tier'},
    {key: 'level', label: 'Level'},
    {key: 'iicount', label: 'iicount'},
    {key: 'compiles', label: 'Compiles', width: 'min-w-50 w-50'},
    {key: 'nativeSize', label: 'Native Size'},
    {key: 'queued', label: 'Queued'},
    {key: 'compileStart', label: 'Compile Start'},
    {key: 'nmethodEmit', label: 'NMethod Emit'},
];

type MethodsTableProps = {
    methods: readonly CompiledMethod[];
    pagination: PaginationControls;
};

export function MethodsTable({methods, pagination}: MethodsTableProps) {
    const location = useLocation();
    const [searchParams, setSearchParams] = useSearchParams();
    const sort = parseMethodsSort(searchParams);

    const hasActiveFilters = parsePackageTokens(searchParams.getAll('packageFilter')).length > 0
        || (searchParams.get('search')?.trim() ?? '') !== '';
    const emptyMessage = pagination.total === 0 && !hasActiveFilters
        ? 'No compilation attempts were recorded for this session.'
        : 'No methods match the current search and filters.';

    return (
        <div className="flex min-h-0 flex-1 flex-col">
            <div
                className="min-h-40 flex-1 overflow-auto **:data-[slot=table-container]:overflow-visible">
                <Table className={cn(dataTableClassName, 'min-w-4xl')}>
                    <TableHeader className={cn(dataTableHeaderClassName, 'sticky top-0 z-10 bg-card')}>
                        <TableRow className="bg-muted/50 hover:bg-transparent">
                            <TableHead colSpan={COLUMNS.length} className="p-2">
                                <MethodsFilterInput countVisible={pagination.total}/>
                            </TableHead>
                        </TableRow>
                        <TableRow className="bg-muted/50 hover:bg-transparent">
                            {COLUMNS.map(column => {
                                const activeDirection = sort?.key === column.key ? sort.direction : null;
                                return (
                                    <TableHead
                                        key={column.key}
                                        className={column.width}
                                        aria-sort={activeDirection === 'asc'
                                            ? 'ascending'
                                            : activeDirection === 'desc' ? 'descending' : 'none'}
                                    >
                                        <button
                                            type="button"
                                            onClick={() => setSearchParams(toggleMethodsSort(searchParams, sort, column.key))}
                                            className={cn(
                                                'inline-flex items-center gap-1 rounded-sm',
                                                activeDirection ? 'text-foreground' : 'hover:text-foreground',
                                            )}
                                        >
                                            {column.label}
                                            {activeDirection === 'asc' &&
                                                <ArrowUp className="size-3" aria-hidden="true"/>}
                                            {activeDirection === 'desc' &&
                                                <ArrowDown className="size-3" aria-hidden="true"/>}
                                        </button>
                                    </TableHead>
                                );
                            })}
                        </TableRow>
                    </TableHeader>
                    <TableBody className={cn(dataTableBodyClassName, '[&_tr]:h-14 [&_td]:h-14')}>
                        {methods.length === 0 ? (
                            <TableRow className="hover:bg-transparent">
                                <TableCell colSpan={COLUMNS.length}>
                                    <div role="status" className="p-6 text-center text-sm text-muted-foreground">
                                        {emptyMessage}
                                    </div>
                                </TableCell>
                            </TableRow>
                        ) : methods.map((method, index) => (
                            <MethodRow
                                key={methodKey(method, pagination.offset + index)}
                                method={method}
                                destination={`${location.pathname}/${encodeURIComponent(method.methodId)}${location.search}`}
                            />
                        ))}
                    </TableBody>
                </Table>
            </div>
            {methods.length > 0 && <Pagination pagination={pagination}/>}
        </div>
    );
}

function methodKey(method: CompiledMethod, index: number): string {
    const prefix = method.signature ? `${method.signature}.${method.methodName}` : method.methodName;
    return method.compileId ? `${prefix}#${method.compileId}` : `${prefix}:${index}`;
}

type MethodRowProps = {
    method: CompiledMethod;
    destination: string
};

const MethodRow = memo(function MethodRow({method, destination}: MethodRowProps) {
    const {compileId, lastCompiler, lastLevel, iicount} = method;
    const handleRowClick = useTableRowNavigation(destination);
    const dataId = compileId ? `${qualifiedMethodName(method)}#${compileId}` : qualifiedMethodName(method);
    const compilerBadge = lastCompiler === null ? null : classificationBadge(lastCompiler, null);

    return (
        <TableRow data-id={dataId} onClick={handleRowClick} className="cursor-pointer">
            <TableCell className="truncate" title={compileId ?? undefined}>{compileId ?? 'N/A'}</TableCell>
            <MethodNameCell method={method}/>
            <TableCell>
                <ClassificationBadge badge={compilerBadge}/>
            </TableCell>
            <TableCell>
                <ClassificationBadge badge={levelBadge(lastLevel)}/>
            </TableCell>
            <TableCell className="truncate font-mono text-xs tabular-nums text-muted-foreground">
                {iicount === null ? 'N/A' : formatCount(iicount)}
            </TableCell>
            <TableCell>
                <CompilerDistribution method={method}/>
            </TableCell>
            <MeasurementCell value={method.nativeSize} format={formatBytes}/>
            <MeasurementCell value={method.queuedMillis} format={formatMillis}/>
            <MeasurementCell value={method.compileStartMillis} format={formatMillis}/>
            <MeasurementCell value={method.methodEmitMillis} format={formatMillis}/>
        </TableRow>
    );
});

function qualifiedMethodName({signature, methodName}: Pick<CompiledMethod, 'signature' | 'methodName'>): string {
    return signature ? `${signature}.${methodName}` : methodName;
}

type MeasurementCellProps = {
    value: number | null;
    format: (value: number | null) => string;
};

function MeasurementCell({value, format}: MeasurementCellProps) {
    return (
        <TableCell>
            <div className="truncate font-mono text-xs tabular-nums text-muted-foreground"
                 title={value !== null ? format(value) : undefined}>
                {format(value)}
            </div>
        </TableCell>
    );
}

function MethodNameCell({method}: { method: CompiledMethod; }) {
    const {signature, methodName, returnTypeName, paramTypeNames, lastCompilationKind, lastCompiler} = method;
    const kindPill = lastCompilationKind !== null ? kindBadge(lastCompilationKind, lastCompiler) : null;

    return (
        <TableCell className="min-w-80 px-3 py-2">
            <div className="min-w-74">
                <MethodSignatureDisplay returnTypeName={returnTypeName}
                                        paramTypeNames={paramTypeNames}
                                        methodName={methodName}
                                        signature={signature}
                                        trailing={kindPill !== null && (
                                            <ClassificationBadge
                                                badge={kindPill}
                                                className="shrink-0 font-mono text-[10px]"
                                                titlePrefix="Last compilation kind: "
                                            />
                                        )}
                />
            </div>
        </TableCell>
    );
}

export function CompilerDistribution({method}: { method: CompiledMethod }) {
    const compilerCountsTotal = method.compilerCounts.length;
    const showLabels = compilerCountsTotal <= 5;
    const hoverExpandRem = getHoverExpandRem(compilerCountsTotal);
    const occurrences = new Map<string, number>();

    return (
        <div className="flex h-8 min-w-44 items-center gap-2">
            <span className="font-mono text-xs tabular-nums text-muted-foreground">
                {compilerCountsTotal} →
            </span>

            <div className="relative h-8 flex-1">
                <div
                    className="group absolute left-0 right-0 top-1/2 flex h-2.5 -translate-y-1/2
                    items-center divide-x divide-black/30 overflow-hidden rounded-full bg-muted/50
                    shadow-sm ring-1 ring-inset ring-black/5
                    transition-[left,right,height,box-shadow] duration-200 ease-out
                    hover:z-50 hover:h-6 hover:shadow-xl hover:shadow-black/25 hover:ring-black/10
                    hover:-left-(--hover-expand) hover:-right-(--hover-expand)"
                    style={{'--hover-expand': `${hoverExpandRem}rem`} as CSSProperties}
                >
                    {method.compilerCounts.map(entry => {
                        const identity = `${entry.compiler ?? ''}\u0000${entry.compilationKind ?? ''}`;
                        const occurrence = occurrences.get(identity) ?? 0;
                        occurrences.set(identity, occurrence + 1);
                        return (
                            <CompilerSegment
                                key={`${identity}-${occurrence}`}
                                entry={entry}
                                showLabel={showLabels}
                            />
                        );
                    })}
                </div>
            </div>
        </div>
    );
}

function getHoverExpandRem(segmentCount: number): number {
    const t = Math.min(1, Math.max(0, (segmentCount - 5) / 25));
    return 3 + t * 10;
}

type CompilerSegmentProps = {
    entry: CompilerCompilationCount;
    showLabel: boolean;
};

function CompilerSegment({entry, showLabel}: CompilerSegmentProps) {
    const {compiler, compilationKind} = entry;
    const {className, label} = classificationEvent(compiler, compilationKind);

    return (
        <div className={`flex h-full min-w-0 flex-1 items-center justify-center overflow-hidden ${className}`}
             title={showLabel ? undefined : label}
        >
            {showLabel && (
                <span className="pointer-events-none min-w-0 whitespace-nowrap rounded px-1.5 py-0.5 text-center
                text-[10px] font-semibold leading-tight bg-background/85 text-foreground opacity-0 scale-90
                transition-[opacity,transform] duration-150 group-hover:scale-100 group-hover:opacity-100">
                    {label}
                </span>
            )}
        </div>
    );
}