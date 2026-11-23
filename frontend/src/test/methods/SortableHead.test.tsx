import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import {Table, TableHeader, TableRow} from '@/components/ui/table.tsx';
import {type Column, SortableHead} from '@/features/workbench/methods/components/SortableHead.tsx';
import type {SortState} from '@/features/workbench/methods/hooks/useMethodsSort.ts';

const column: Column = {key: 'method', label: 'Method', width: 'w-90'};

function renderHead(sort: SortState = {key: 'method', direction: 'asc'}, onSortToggle = vi.fn()) {
    return render(
        <Table>
            <TableHeader>
                <TableRow>
                    <SortableHead column={column} sort={sort} onSortToggle={onSortToggle}/>
                </TableRow>
            </TableHeader>
        </Table>
    );
}

describe('SortableHead', () => {
    afterEach(cleanup);

    it('renders column label and ascending aria-sort', () => {
        renderHead({key: 'method', direction: 'asc'});

        const th = screen.getByRole('columnheader', {name: /method/i});
        expect(th.getAttribute('aria-sort')).toBe('ascending');
    });

    it('renders descending aria-sort when direction is desc', () => {
        renderHead({key: 'method', direction: 'desc'});

        const th = screen.getByRole('columnheader', {name: /method/i});
        expect(th.getAttribute('aria-sort')).toBe('descending');
    });

    it('renders aria-sort="none" when not active sort column', () => {
        renderHead({key: 'compileId', direction: 'asc'});

        const th = screen.getByRole('columnheader', {name: /method/i});
        expect(th.getAttribute('aria-sort')).toBe('none');
    });

    it('invokes onSortToggle with column key on click', () => {
        const onSortToggle = vi.fn();
        renderHead({key: 'method', direction: 'asc'}, onSortToggle);

        fireEvent.click(screen.getByRole('button', {name: /method/i}));
        expect(onSortToggle).toHaveBeenCalledWith('method');
    });
});
