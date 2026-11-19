import {useState} from 'react';
import {ArrowDown, ArrowUp} from 'lucide-react';
import {cn} from 'cn';
import {methodKey, type MethodSummary} from '../method-summary.ts';
import type {SortKey, SortState} from '../hooks/useMethodsQuery.ts';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName,
} from '@/components/common/table/table-styles.ts';

import {MethodRow} from './MethodRow.tsx';
import {MethodsPagination} from './MethodsPagination.tsx';

const PAGE_SIZE = 100;

type MethodsTableProps = {
    summaries: MethodSummary[];
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

type Column = {
    key: SortKey;
    label: string;
};

type SortableHeadProps = {
    column: Column;
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

const COLUMNS: Column[] = [
    {key: 'compileId', label: 'Compile Id'},
    {key: 'method', label: 'Method'},
    {key: 'compiler', label: 'Tier'},
    {key: 'level', label: 'Level'},
    {key: 'iicount', label: 'iicount'},
    {key: 'comp', label: 'Compiles'},
    {key: 'native_size', label: 'Native Size'},
    {key: 'queued', label: 'Queued'},
    {key: 'compile_start', label: 'Compile Start'},
    {key: 'nmethod_emit', label: 'NMethod Emit'},
];

export function MethodsTable({summaries, sort, onSortToggle}: MethodsTableProps) {
    const [page, setPage] = useState(0);
    const [lastSummaries, setLastSummaries] = useState(summaries);
    if (lastSummaries !== summaries) {
        setLastSummaries(summaries);
        setPage(0);
    }

    const pageCount = Math.max(1, Math.ceil(summaries.length / PAGE_SIZE));
    const currentPage = Math.min(page, pageCount - 1);
    const visible = summaries.slice(currentPage * PAGE_SIZE, (currentPage + 1) * PAGE_SIZE);

    return (
        <div>
            <Table className={`${dataTableClassName} min-w-4xl`}>
                <TableHeader className={dataTableHeaderClassName}>
                    <TableRow className="hover:bg-transparent">
                        {COLUMNS.map((column) => (
                            <SortableHead
                                key={column.key}
                                column={column}
                                sort={sort}
                                onSortToggle={onSortToggle}
                            />
                        ))}
                    </TableRow>
                </TableHeader>
                <TableBody className={dataTableBodyClassName}>
                    {visible.map((summary, index) => (
                        <MethodRow key={methodKey(summary.method, index)} summary={summary}/>
                    ))}
                </TableBody>
            </Table>

            {pageCount > 1 && (
                <MethodsPagination page={currentPage} pageCount={pageCount} total={summaries.length}
                                   pageSize={PAGE_SIZE} onPageChange={setPage}/>
            )}
        </div>
    );
}

export function SortableHead({column, sort, onSortToggle}: SortableHeadProps) {
    const active = sort.key === column.key;
    const direction = active ? sort.direction : null;

    return (
        <TableHead>
            <button
                type="button"
                onClick={() => onSortToggle(column.key)}
                className={cn(
                    'flex items-center gap-1 rounded-sm text-xs font-semibold uppercase tracking-wider',
                    active ? 'text-foreground' : 'text-muted-foreground hover:text-foreground',
                )}
            >
                {column.label}
                {direction === 'asc' && <ArrowUp className="size-3"/>}
                {direction === 'desc' && <ArrowDown className="size-3"/>}
            </button>
        </TableHead>
    );
}
