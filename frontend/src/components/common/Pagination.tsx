import {cn} from 'cn';
import {useId} from 'react';
import {formatCount} from '@/lib/format.ts';
import {Button} from '@/components/ui/button.tsx';
import {Field} from '@/components/ui/field.tsx';
import {Pagination as PaginationRoot, PaginationContent, PaginationItem,} from '@/components/ui/pagination.tsx';
import {Select, SelectContent, SelectGroup, SelectItem, SelectTrigger, SelectValue,} from '@/components/ui/select.tsx';
import {ChevronLeft, ChevronRight} from 'lucide-react';
import type {PaginationControls} from "@/hooks/usePagination.ts";

type PaginationProps = {
    pagination: PaginationControls;
    className?: string;
};

export function Pagination({pagination, className}: PaginationProps) {
    const selectId = useId();
    const {
        page,
        pageCount,
        pageSize,
        pageSizeOptions,
        start,
        end,
        total,
        hasPrevious,
        hasNext,
        setPage,
        setLimit,
    } = pagination;

    return (
        <div className={cn(
            'flex items-center justify-between gap-4 bg-muted/50 px-3 py-2 text-xs text-muted-foreground',
            className,
        )}>
            <div className="flex items-center gap-4">
                <Field orientation="horizontal" className="w-fit">
                    <Select
                        value={String(pageSize)}
                        onValueChange={value => setLimit(Number(value))}
                    >
                        <SelectTrigger className="w-20" id={selectId} aria-label="Rows per page">
                            <SelectValue/>
                        </SelectTrigger>
                        <SelectContent align="start">
                            <SelectGroup>
                                {pageSizeOptions.map((size: number) => (
                                    <SelectItem key={size} value={String(size)}>
                                        {size}
                                    </SelectItem>
                                ))}
                            </SelectGroup>
                        </SelectContent>
                    </Select>
                </Field>
                <p>Showing {start}–{end} of {formatCount(total)}</p>
            </div>

            {pageCount > 1 && (
                <PaginationRoot className="mx-0 w-auto">
                    <PaginationContent>
                        <PaginationItem>
                            <Button
                                variant="ghost"
                                size="default"
                                className="gap-1 px-2.5 sm:pl-2.5"
                                disabled={!hasPrevious}
                                aria-label="Go to previous page"
                                onClick={() => setPage(page - 1)}
                            >
                                <ChevronLeft/>
                                <span className="hidden sm:block">Previous</span>
                            </Button>
                        </PaginationItem>
                        <PaginationItem>
                            <span className="px-2 font-mono tabular-nums">
                                {page + 1} / {pageCount}
                            </span>
                        </PaginationItem>
                        <PaginationItem>
                            <Button
                                variant="ghost"
                                size="default"
                                className="gap-1 px-2.5 sm:pr-2.5"
                                disabled={!hasNext}
                                aria-label="Go to next page"
                                onClick={() => setPage(page + 1)}
                            >
                                <span className="hidden sm:block">Next</span>
                                <ChevronRight/>
                            </Button>
                        </PaginationItem>
                    </PaginationContent>
                </PaginationRoot>
            )}
        </div>
    );
}