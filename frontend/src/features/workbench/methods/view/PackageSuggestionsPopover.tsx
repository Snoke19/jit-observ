import type {ReactNode, RefObject} from 'react';
import {cn} from 'cn';
import {Popover, PopoverContent} from '@/components/ui/popover.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

function Kbd({children}: { children: ReactNode }) {
    return <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">{children}</kbd>;
}

type PackageSuggestionsPopoverProps = {
    anchorRef: RefObject<HTMLElement | null>;
    open: boolean;
    onOpenChange: (open: boolean) => void;
    loading: boolean;
    error?: unknown;
    onRetry?: () => void;
    matches: readonly PackageOption[];
    visible: readonly PackageOption[];
    listBoxId: string;
    highlightIndex: number;
    onSelect: (name: string) => void;
};

export function PackageSuggestionsPopover({
                                              anchorRef,
                                              open,
                                              onOpenChange,
                                              loading,
                                              error,
                                              onRetry,
                                              matches,
                                              visible,
                                              listBoxId,
                                              highlightIndex,
                                              onSelect,
                                          }: PackageSuggestionsPopoverProps) {
    const showError = error != null && !loading && matches.length === 0;

    return (
        <Popover open={open} onOpenChange={nextOpen => !nextOpen && onOpenChange(false)}>
            <PopoverContent anchor={anchorRef} sideOffset={5} className="p-0" initialFocus={false}>
                <div className="flex h-full w-full flex-col overflow-hidden">
                    <div className="flex items-center justify-between border-b border-border/60 px-3 py-2">
                        <span className="text-xs font-medium text-muted-foreground">Packages</span>
                        <span className="text-xs tabular-nums text-muted-foreground">
                            {matches.length.toLocaleString()} matching
                        </span>
                    </div>
                    {showError ? (
                        <div className="px-3 py-2">
                            <p className="text-xs text-destructive">Failed to load packages.</p>
                            <button type="button" onClick={onRetry}
                                    className="mt-2 rounded px-2 py-1 text-xs font-medium hover:bg-accent/60">
                                Retry
                            </button>
                        </div>
                    ) : (
                        <>
                            {loading && matches.length === 0 && (
                                <div className="px-3 py-2">
                                    <p className="text-xs text-muted-foreground">Loading packages…</p>
                                </div>
                            )}
                            <div id={listBoxId} role="listbox"
                                 className="max-h-64 overflow-y-auto overflow-x-hidden p-1">
                                {visible.map((option, index) => {
                                    const isHighlighted = index === highlightIndex;
                                    return (
                                        <div key={option.name}
                                             tabIndex={-1}
                                             id={`${listBoxId}-option-${index}`}
                                             role="option"
                                             aria-selected={isHighlighted}
                                             onMouseDown={event => event.preventDefault()}
                                             onClick={() => onSelect(option.name)}
                                             className={cn(
                                                 'flex h-auto w-full cursor-pointer select-none items-center justify-between gap-3 ' +
                                                 'rounded-md px-2.5 py-2 text-left text-xs font-normal ' +
                                                 'hover:bg-accent/60 hover:text-accent-foreground',
                                                 isHighlighted && 'bg-accent text-accent-foreground',
                                             )}
                                        >
                                    <span className="min-w-0 truncate font-mono"
                                          title={option.name}>{option.name}</span>
                                            <span
                                                className="shrink-0 rounded bg-muted px-1.5 py-0.5 text-[11px] tabular-nums text-muted-foreground">
                                        {option.count.toLocaleString()}
                                    </span>
                                        </div>
                                    );
                                })}
                            </div>
                        </>
                    )}
                    <div className="border-t border-border/60 px-3 py-1.5">
                        <p className="text-[10px] text-muted-foreground">
                            <Kbd>↑</Kbd> <Kbd>↓</Kbd> to navigate
                            <span className="mx-1.5">·</span>
                            <Kbd>Enter</Kbd> to select
                            <span className="mx-1.5">·</span>
                            <Kbd>Esc</Kbd> to close
                        </p>
                    </div>
                </div>
            </PopoverContent>
        </Popover>
    );
}