import {useState} from 'react';
import {ArrowDown, ArrowUp} from 'lucide-react';
import {cn} from 'cn';
import type {CompiledMethod} from '@/lib/api/types.ts';
import type {SortKey, SortState} from '../hooks/useMethodsQuery.ts';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName
} from '@/components/common/table/table-styles.ts';
import {MethodRow} from './MethodRow.tsx';
import {MethodsPagination} from './MethodsPagination.tsx';

const PAGE_SIZE = 100;

type MethodsTableProps = {
    methods: readonly CompiledMethod[];
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

type Column = { key: SortKey; label: string; width?: string };
type SortableHeadProps = Pick<MethodsTableProps, 'sort' | 'onSortToggle'> & { column: Column };

const COLUMNS: Column[] = [
    {key: 'compileId', label: 'Compile Id'},
    {key: 'method', label: 'Method', width: 'w-90'},
    {key: 'compiler', label: 'Tier'},
    {key: 'level', label: 'Level'},
    {key: 'iicount', label: 'iicount'},
    {key: 'comp', label: 'Compiles', width: 'w-50'},
    {key: 'native_size', label: 'Native Size'},
    {key: 'queued', label: 'Queued'},
    {key: 'compile_start', label: 'Compile Start'},
    {key: 'nmethod_emit', label: 'NMethod Emit'},
];

function methodKey(method: CompiledMethod, index: number): string {
    const prefix = method.signature ? `${method.signature}.${method.methodName}` : method.methodName;
    return method.compileId ? `${prefix}#${method.compileId}` : `${prefix}:${index}`;
}

export function MethodsTable({methods, sort, onSortToggle}: MethodsTableProps) {
    const [pagination, setPagination] = useState({methods, page: 0});
    const pageCount = Math.max(1, Math.ceil(methods.length / PAGE_SIZE));
    const currentPage = pagination.methods === methods ? Math.min(pagination.page, pageCount - 1) : 0;
    const start = currentPage * PAGE_SIZE;
    const visible = methods.slice(start, start + PAGE_SIZE);

    return (
        <div>
            <Table className={`${dataTableClassName} min-w-4xl`}>
                {/*// border-border [&_th:not(:first-child)]:border-l [&_thead_th]:border-b-2 [&_td:not(:first-child)]:border-l [&_tbody_tr]:border-t`}>*/}
                <TableHeader className={dataTableHeaderClassName}>
                    <TableRow className="hover:bg-transparent">
                        {COLUMNS.map(column => (
                            <SortableHead key={column.key} column={column} sort={sort} onSortToggle={onSortToggle}/>
                        ))}
                    </TableRow>
                </TableHeader>
                <TableBody className={dataTableBodyClassName}>
                    {visible.map((method, index) => (
                        <MethodRow key={methodKey(method, start + index)} method={method}/>
                    ))}
                </TableBody>
            </Table>
            {pageCount > 1 && (
                <MethodsPagination page={currentPage} pageCount={pageCount} total={methods.length}
                                   pageSize={PAGE_SIZE} onPageChange={page => setPagination({methods, page})}/>
            )}
        </div>
    );
}

export function SortableHead({column, sort, onSortToggle}: SortableHeadProps) {
    const active = sort.key === column.key;
    const direction = active ? sort.direction : null;
    return (
        <TableHead className={column.width}>
            <button type="button" onClick={() => onSortToggle(column.key)} className={cn(
                'flex items-center gap-1 rounded-sm text-xs font-semibold uppercase tracking-wider',
                active ? 'text-foreground' : 'text-muted-foreground hover:text-foreground',
            )}>
                {column.label}
                {direction === 'asc' && <ArrowUp className="size-3"/>}
                {direction === 'desc' && <ArrowDown className="size-3"/>}
            </button>
        </TableHead>
    );
}
