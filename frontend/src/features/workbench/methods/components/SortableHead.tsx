import {ArrowDown, ArrowUp} from 'lucide-react';
import {cn} from 'cn';
import {TableHead} from '@/components/ui/table.tsx';
import type {SortKey, SortState} from '../hooks/useMethodsSort.ts';

export type Column = { key: SortKey; label: string; width?: string };

type SortableHeadProps = {
    column: Column;
    sort: SortState;
    onSortToggle: (key: SortKey) => void;
};

export function SortableHead({column, sort, onSortToggle}: SortableHeadProps) {
    const active = sort.key === column.key;
    const direction = active ? sort.direction : null;
    const ariaSort = direction === 'asc' ? 'ascending' : direction === 'desc' ? 'descending' : 'none';

    return (
        <TableHead className={column.width} aria-sort={ariaSort}>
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