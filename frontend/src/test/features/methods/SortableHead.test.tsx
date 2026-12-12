import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {Table, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {type Column, SortableHead} from '@/features/workbench/methods/components/SortableHead.tsx';
import type {SortState} from '@/features/workbench/methods/hooks/useMethodsSort.ts';

const column: Column = {key: 'method', label: 'Method', width: 'w-90'};

function renderHead(
    sort: SortState = {key: 'method', direction: 'asc'},
    onSortToggle = vi.fn(),
    col: Column = column,
) {
    return render(
        <Table>
            <TableHeader>
                <TableRow>
                    <SortableHead column={col} sort={sort} onSortToggle={onSortToggle}/>
                </TableRow>
            </TableHeader>
        </Table>,
    );
}

describe('SortableHead', () => {
    afterEach(cleanup);

    it('invokes onSortToggle with column key on click', () => {
        const onSortToggle = vi.fn();
        renderHead({key: 'method', direction: 'asc'}, onSortToggle);

        fireEvent.click(screen.getByText('Method'));
        expect(onSortToggle).toHaveBeenCalledWith('method');
    });

    it('highlights active column and renders direction icon only when active', () => {
        const {container, rerender} = render(
            <Table>
                <TableHeader>
                    <TableRow>
                        <SortableHead column={column} sort={{key: 'method', direction: 'asc'}} onSortToggle={vi.fn()}/>
                    </TableRow>
                </TableHeader>
            </Table>,
        );

        const activeButton = screen.getByText('Method').closest('button')!;
        expect(activeButton.className).toContain('text-foreground');
        expect(container.querySelector('svg')).not.toBeNull();

        rerender(
            <Table>
                <TableHeader>
                    <TableRow>
                        <SortableHead column={column} sort={{key: 'compileId', direction: 'desc'}}
                                      onSortToggle={vi.fn()}/>
                    </TableRow>
                </TableHeader>
            </Table>,
        );

        const inactiveButton = screen.getByText('Method').closest('button')!;
        expect(inactiveButton.className).toContain('text-muted-foreground');
        expect(container.querySelector('svg')).toBeNull();
    });

    it('applies width class and optional widthRem inline style', () => {
        renderHead({key: 'method', direction: 'asc'}, vi.fn(), {
            key: 'method',
            label: 'Method',
            width: 'min-w-80',
            widthRem: 24,
        });

        const th = screen.getByText('Method').closest('th')!;
        expect(th.className).toContain('min-w-80');
        expect(th.style.width).toBe('24rem');
    });
});
