import {cn} from 'cn';
import {useLocation} from 'react-router';
import type {CompiledMethod} from '@/lib/api/types.ts';
import type {SortKey, SortState} from '../hooks/useMethodsSort.ts';
import {Table, TableBody, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName,
} from '@/components/common/table/table-styles.ts';
import {MethodRow} from './MethodRow.tsx';
import {MethodsPagination} from './MethodsPagination.tsx';
import {type Column, SortableHead} from './SortableHead.tsx';
import {usePaginatedList} from '@/hooks/usePaginatedList.ts';

const PAGE_SIZE = 100;

const COLUMNS: Column[] = [
    {key: 'compileId', label: 'Compile Id'},
    {key: 'method', label: 'Method', width: 'min-w-80 w-90'},
    {key: 'compiler', label: 'Tier'},
    {key: 'level', label: 'Level'},
    {key: 'iicount', label: 'iicount'},
    {key: 'comp', label: 'Compiles', width: 'min-w-50 w-50'},
    {key: 'native_size', label: 'Native Size'},
    {key: 'queued', label: 'Queued'},
    {key: 'compile_start', label: 'Compile Start'},
    {key: 'nmethod_emit', label: 'NMethod Emit'},
];

type MethodsTableProps = {
    methods: readonly CompiledMethod[];
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

function methodKey(method: CompiledMethod, index: number): string {
    const prefix = method.signature ? `${method.signature}.${method.methodName}` : method.methodName;
    return method.compileId ? `${prefix}#${method.compileId}` : `${prefix}:${index}`;
}

export function MethodsTable({methods, sort, onSortToggle}: MethodsTableProps) {
    const location = useLocation();
    const {page, pageCount, start, visible, setPage} = usePaginatedList(methods, PAGE_SIZE);

    return (
        <div className="flex min-h-0 flex-1 flex-col">
            <div
                className="min-h-40 flex-1 overflow-auto **:data-[slot=table-container]:overflow-visible">
                <Table className={cn(dataTableClassName, 'min-w-4xl')}>
                    <TableHeader className={cn(dataTableHeaderClassName, 'sticky top-0 z-10 bg-card')}>
                        <TableRow className="bg-muted/50 hover:bg-transparent">
                            {COLUMNS.map(column => (
                                <SortableHead key={column.key} column={column} sort={sort} onSortToggle={onSortToggle}/>
                            ))}
                        </TableRow>
                    </TableHeader>
                    <TableBody className={cn(dataTableBodyClassName, '[&_tr]:h-14 [&_td]:h-14')}>
                        {visible.map((method, index) => (
                            <MethodRow
                                key={methodKey(method, start + index)}
                                method={method}
                                destination={`${location.pathname}/${encodeURIComponent(method.methodId)}${location.search}`}
                            />
                        ))}
                    </TableBody>
                </Table>
            </div>
            {pageCount > 1 && (
                <MethodsPagination
                    page={page}
                    pageCount={pageCount}
                    total={methods.length}
                    pageSize={PAGE_SIZE}
                    onPageChange={setPage}
                />
            )}
        </div>
    );
}