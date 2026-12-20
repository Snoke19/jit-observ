import {cn} from 'cn';
import {useLocation} from 'react-router';
import type {CompiledMethod} from '@/lib/api/types.ts';
import {Table, TableBody, TableHead, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName,
} from '@/components/common/table/table-styles.ts';
import {Pagination} from '@/components/common/Pagination.tsx';
import {MethodRow} from './MethodRow.tsx';
import type {PaginationControls} from "@/hooks/usePagination.ts";

const COLUMNS = [
    {label: 'Compile Id'},
    {label: 'Method', width: 'min-w-80 w-90'},
    {label: 'Tier'},
    {label: 'Level'},
    {label: 'iicount'},
    {label: 'Compiles', width: 'min-w-50 w-50'},
    {label: 'Native Size'},
    {label: 'Queued'},
    {label: 'Compile Start'},
    {label: 'NMethod Emit'},
];

type MethodsTableProps = {
    methods: readonly CompiledMethod[];
    pagination: PaginationControls;
};

function methodKey(method: CompiledMethod, index: number): string {
    const prefix = method.signature ? `${method.signature}.${method.methodName}` : method.methodName;
    return method.compileId ? `${prefix}#${method.compileId}` : `${prefix}:${index}`;
}

export function MethodsTable({methods, pagination}: MethodsTableProps) {
    const location = useLocation();

    return (
        <div className="flex min-h-0 flex-1 flex-col">
            <div
                className="min-h-40 flex-1 overflow-auto **:data-[slot=table-container]:overflow-visible">
                <Table className={cn(dataTableClassName, 'min-w-4xl')}>
                    <TableHeader className={cn(dataTableHeaderClassName, 'sticky top-0 z-10 bg-card')}>
                        <TableRow className="bg-muted/50 hover:bg-transparent">
                            {COLUMNS.map(column => (
                                <TableHead key={column.label} className={column.width}>
                                    {column.label}
                                </TableHead>
                            ))}
                        </TableRow>
                    </TableHeader>
                    <TableBody className={cn(dataTableBodyClassName, '[&_tr]:h-14 [&_td]:h-14')}>
                        {methods.map((method, index) => (
                            <MethodRow
                                key={methodKey(method, pagination.offset + index)}
                                method={method}
                                destination={`${location.pathname}/${encodeURIComponent(method.methodId)}${location.search}`}
                            />
                        ))}
                    </TableBody>
                </Table>
            </div>
            <Pagination pagination={pagination}/>
        </div>
    );
}