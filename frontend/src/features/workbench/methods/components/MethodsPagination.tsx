import {formatCount} from '@/lib/format.ts';
import {Button} from '@/components/ui/button.tsx';
import {ChevronLeft, ChevronRight} from 'lucide-react';

type MethodsPaginationProps = {
    page: number;
    pageCount: number;
    total: number;
    pageSize: number;
    onPageChange: (page: number) => void;
};

export function MethodsPagination({
                                      page,
                                      pageCount,
                                      total,
                                      pageSize,
                                      onPageChange,
                                  }: MethodsPaginationProps) {
    const start = page * pageSize + 1;
    const end = Math.min((page + 1) * pageSize, total);

    return (
        <div className="flex items-center justify-between gap-3 bg-muted/50 px-3 py-2 text-xs text-muted-foreground">
            <p>Showing {start}–{end} of {formatCount(total)}</p>
            <div className="flex items-center gap-1">
                <Button variant="ghost" size="icon" className="size-7" disabled={page === 0}
                        aria-label="Previous page"
                        onClick={() => onPageChange(page - 1)}>
                    <ChevronLeft/>
                </Button>
                <span className="font-mono tabular-nums">
                    {page + 1} / {pageCount}
                </span>
                <Button variant="ghost" size="icon" className="size-7" disabled={page >= pageCount - 1}
                        aria-label="Next page"
                        onClick={() => onPageChange(page + 1)}>
                    <ChevronRight/>
                </Button>
            </div>
        </div>
    );
}