import type {ReactNode} from 'react';
import {FilterX} from 'lucide-react';
import {cn} from 'cn';
import {Button} from '@/components/ui/button.tsx';
import {StatusPanel} from '@/components/common/status-panel/StatusPanel.tsx';
import {TableCard} from '@/components/common/table/TableCard.tsx';
import FilterToolbar from '@/components/common/toolbar/FilterToolbar.tsx';
import {
    dataTableBodyClassName,
    dataTableClassName,
    dataTableHeaderClassName
} from '@/components/common/table/table-styles.ts';
import {Table, TableBody, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {useFilter} from '@/hooks/useFilter.ts';

type DataTableCardProps<T> = {
    items: T[];
    getSearchText: (item: T) => string | null | undefined;
    filterLabel: string;
    filterPlaceholder: string;
    action: ReactNode;
    empty: ReactNode;
    filteredEmptyText: string;
    refreshing: boolean;
    tableClassName?: string;
    ariaLabel?: string;
    columns: ReactNode;
    renderRow: (item: T) => ReactNode;
};

export function DataTableCard<T>({
                                     items,
                                     getSearchText,
                                     filterLabel,
                                     filterPlaceholder,
                                     action,
                                     empty,
                                     filteredEmptyText,
                                     refreshing,
                                     tableClassName,
                                     ariaLabel,
                                     columns,
                                     renderRow,
                                 }: DataTableCardProps<T>) {
    const {filterQuery, setFilterQuery, visibleItems} = useFilter(items, getSearchText);
    const hasItems = items.length > 0;
    const showTable = hasItems && visibleItems.length > 0;

    return (
        <TableCard>
            <FilterToolbar
                filterValue={filterQuery}
                onFilterChange={setFilterQuery}
                filterLabel={filterLabel}
                placeholder={filterPlaceholder}
                countItems={showTable ? visibleItems.length : 0}
                refreshing={refreshing}
                action={action}
            />
            {!hasItems && empty}
            {hasItems && !showTable && (
                <StatusPanel
                    className="rounded-none border-0 bg-transparent shadow-none"
                    role="status"
                    action={
                        <Button variant="outline" onClick={() => setFilterQuery('')}>
                            <FilterX data-icon="inline-start"/> Clear filter
                        </Button>
                    }
                >
                    {filteredEmptyText}
                </StatusPanel>
            )}
            {showTable && (
                <Table aria-label={ariaLabel} className={cn(dataTableClassName, tableClassName)}>
                    <TableHeader className={dataTableHeaderClassName}>
                        <TableRow className="hover:bg-transparent">
                            {columns}
                        </TableRow>
                    </TableHeader>
                    <TableBody className={cn(
                        dataTableBodyClassName,
                        refreshing && 'opacity-60 transition-opacity pointer-events-none'
                    )}>
                        {visibleItems.map(renderRow)}
                    </TableBody>
                </Table>
            )}
        </TableCard>
    );
}
