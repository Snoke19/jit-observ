import type {KeyboardEvent, ReactNode} from 'react';
import {useCallback, useEffect, useId, useLayoutEffect, useMemo, useRef, useState} from 'react';
import {Search, X} from 'lucide-react';
import {cn} from 'cn';
import {Badge} from '@/components/ui/badge.tsx';
import {Button} from '@/components/ui/button.tsx';
import {InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput} from '@/components/ui/input-group.tsx';
import {Popover, PopoverContent} from '@/components/ui/popover.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

const MAX_VISIBLE_SUGGESTIONS = 50;
const SEARCH_APPLY_DEBOUNCE_MS = 300;

type MethodsFilterInputProps = {
    appliedQuery: string;
    onApplyQuery: (value: string) => void;
    packages: readonly PackageOption[];
    packagesLoading?: boolean;
    selected: readonly string[];
    onSelect: (token: string) => void;
    onRemove: (token: string) => void;
    onClear: () => void;
    countVisible: number;
    countTotal: number;
};

function matchesQuery(option: PackageOption, needle: string, selected: readonly string[]): boolean {
    if (selected.includes(option.name)) return false;
    return needle === '' || option.name.toLowerCase().includes(needle);
}

function isApplicable(value: string, appliedQuery: string): boolean {
    return value.trim() !== appliedQuery.trim();
}

function Kbd({children}: { children: ReactNode }) {
    return <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">{children}</kbd>;
}

export function MethodsFilterInput({
                                       appliedQuery,
                                       onApplyQuery,
                                       packages,
                                       packagesLoading = false,
                                       selected,
                                       onSelect,
                                       onRemove,
                                       onClear,
                                       countVisible,
                                       countTotal,
                                   }: MethodsFilterInputProps) {

    const containerRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
    const appliedQueryRef = useRef(appliedQuery);
    const listBoxId = useId();

    const [draft, setDraft] = useState(appliedQuery);
    const [prevAppliedQuery, setPrevAppliedQuery] = useState(appliedQuery);
    if (prevAppliedQuery !== appliedQuery) {
        setPrevAppliedQuery(appliedQuery);
        setDraft(appliedQuery);
    }

    const [open, setOpen] = useState(false);
    const [highlighted, setHighlighted] = useState<string | null>(null);

    const cancelTimer = useCallback(() => {
        if (timerRef.current !== null) {
            clearTimeout(timerRef.current);
            timerRef.current = null;
        }
    }, []);

    // Synchronously track appliedQuery and cancel pending debounce timers before paint/macrotasks
    useLayoutEffect(() => {
        appliedQueryRef.current = appliedQuery;
        cancelTimer();
        return cancelTimer;
    }, [appliedQuery, cancelTimer]);

    const matches = useMemo(() => {
        const needle = draft.trim().toLowerCase();
        return packages.filter(option => matchesQuery(option, needle, selected));
    }, [packages, draft, selected]);

    const visibleSuggestions = useMemo(() => matches.slice(0, MAX_VISIBLE_SUGGESTIONS), [matches]);
    const hiddenCount = matches.length - visibleSuggestions.length;

    const highlightIndex = highlighted !== null
        ? visibleSuggestions.findIndex(option => option.name === highlighted)
        : -1;

    useEffect(() => {
        if (!open || highlightIndex < 0) return;

        document.getElementById(`${listBoxId}-option-${highlightIndex}`)?.scrollIntoView?.({block: 'nearest'});
    }, [highlightIndex, listBoxId, open]);

    const close = useCallback(() => {
        setOpen(false);
        setHighlighted(null);
    }, []);

    const select = useCallback((value: string) => {
        const token = value.trim();
        if (!token) {
            return;
        }

        cancelTimer();
        onSelect(token);
        setDraft('');
        close();
        inputRef.current?.focus();
    }, [cancelTimer, onSelect, close]);

    const applyDraft = useCallback(() => {
        cancelTimer();

        if (!isApplicable(draft, appliedQuery)) {
            return;
        }

        onApplyQuery(draft);
    }, [cancelTimer, draft, appliedQuery, onApplyQuery]);

    const removePackage = useCallback((token: string) => {
        cancelTimer();
        setDraft(appliedQuery);
        onRemove(token);
    }, [cancelTimer, appliedQuery, onRemove]);

    const handleClear = useCallback(() => {
        cancelTimer();
        setDraft('');
        onClear();
    }, [cancelTimer, onClear]);

    const handleQueryChange = useCallback((value: string) => {
        setDraft(value);
        setHighlighted(null);
        const needle = value.trim().toLowerCase();
        setOpen(packages.some(option => matchesQuery(option, needle, selected)));

        cancelTimer();
        if (isApplicable(value, appliedQuery)) {
            const baseQuery = appliedQuery;
            const timerId = setTimeout(() => {
                if (timerRef.current !== timerId) {
                    return;
                }
                timerRef.current = null;
                if (baseQuery !== appliedQueryRef.current) {
                    return;
                }
                if (!isApplicable(value, appliedQueryRef.current)) {
                    return;
                }
                onApplyQuery(value);
            }, SEARCH_APPLY_DEBOUNCE_MS);
            timerRef.current = timerId;
        }
    }, [packages, selected, cancelTimer, appliedQuery, onApplyQuery]);

    const handleKeyDown = useCallback((event: KeyboardEvent<HTMLInputElement>) => {
        switch (event.key) {
            case 'ArrowDown': {
                event.preventDefault();
                if (visibleSuggestions.length === 0) {
                    return;
                }

                if (!open) {
                    setOpen(true);
                    setHighlighted(visibleSuggestions[0]?.name ?? null);
                    return;
                }

                const nextIndex = highlightIndex >= visibleSuggestions.length - 1 ? 0 : highlightIndex + 1;
                setHighlighted(visibleSuggestions[nextIndex].name);
                break;
            }
            case 'ArrowUp': {
                event.preventDefault();
                if (visibleSuggestions.length === 0) {
                    return;
                }

                if (!open) {
                    setOpen(true);
                    setHighlighted(visibleSuggestions.at(-1)?.name ?? null);
                    return;
                }

                const previousIndex = highlightIndex <= 0 ? visibleSuggestions.length - 1 : highlightIndex - 1;
                setHighlighted(visibleSuggestions[previousIndex].name);
                break;
            }
            case 'Enter': {
                event.preventDefault();
                const trimmed = draft.trim();
                const exact = trimmed ? packages.find(option => option.name === trimmed) : undefined;

                if (highlightIndex >= 0) {
                    select(visibleSuggestions[highlightIndex].name);
                } else if (exact && !selected.includes(exact.name)) {
                    select(exact.name);
                } else if (exact) {
                    close();
                } else if (trimmed && visibleSuggestions.length > 0) {
                    select(visibleSuggestions[0].name);
                } else {
                    applyDraft();
                }

                break;
            }
            case 'Backspace': {
                if (!draft && selected.length > 0) {
                    removePackage(selected[selected.length - 1]);
                }

                break;
            }
            case 'Escape': {
                if (open) {
                    event.preventDefault();
                    close();
                }

                break;
            }
        }
    }, [visibleSuggestions, open, highlightIndex, draft, packages, selected, select, close, applyDraft, removePackage]);

    return (
        <div ref={containerRef} className="relative w-full min-w-0">
            <InputGroup
                className={cn('h-auto min-h-9 flex-wrap gap-1.5 px-2 py-1', 'bg-background', open && 'border-ring')}>
                <InputGroupAddon>
                    <Search className="size-3.5 text-muted-foreground"/>
                </InputGroupAddon>
                {selected.map(token => (
                    <Badge key={token} variant="outline"
                           className="min-w-0 max-w-64 rounded-md border-border/70 bg-muted/70 hover:border-border hover:bg-muted">
                        <span className="min-w-0 truncate font-mono text-foreground" title={token}>{token}</span>
                        <button type="button"
                                aria-label={`Remove package ${token}`}
                                title={`Remove package ${token}`}
                                className="shrink-0 rounded-sm p-0.5 text-muted-foreground transition-colors
                                hover:bg-background hover:text-foreground focus-visible:outline-none focus-visible:ring-2
                                focus-visible:ring-ring"
                                onClick={() => removePackage(token)}>
                            <X className="size-3"/>
                        </button>
                    </Badge>
                ))}
                <InputGroupInput
                    ref={inputRef}
                    value={draft}
                    onChange={event => handleQueryChange(event.target.value)}
                    onClick={() => {
                        if (matches.length > 0 || packagesLoading) {
                            setOpen(true);
                        }
                    }}
                    onKeyDown={handleKeyDown}
                    placeholder="Search or filter by package..."
                    autoComplete="off"
                    spellCheck={false}
                    role="combobox"
                    aria-label="Search and filter by package"
                    aria-expanded={open}
                    aria-controls={open ? listBoxId : undefined}
                    aria-activedescendant={open && highlightIndex >= 0 ? `${listBoxId}-option-${highlightIndex}` : undefined}
                    className="h-6 min-w-32 px-1 font-mono text-xs text-foreground placeholder:font-sans placeholder:text-muted-foreground"
                />
                {(draft !== '' || selected.length > 0) && (
                    <InputGroupButton size="icon-xs" aria-label="Clear filters" title="Clear filters"
                                      onClick={() => handleClear()}>
                        <X/>
                    </InputGroupButton>
                )}
                <InputGroupAddon align="inline-end" className="text-xs">
                    {countVisible === countTotal ? `${countTotal}` : `${countVisible} / ${countTotal}`}
                </InputGroupAddon>
            </InputGroup>
            <Popover open={open} onOpenChange={nextOpen => !nextOpen && close()}>
                <PopoverContent anchor={containerRef} sideOffset={5} className="p-0" initialFocus={false}>
                    <div className="flex h-full w-full flex-col overflow-hidden">
                        <div className="flex items-center justify-between border-b border-border/60 px-3 py-2">
                            <span className="text-xs font-medium text-muted-foreground">Packages</span>
                            <span className="text-xs tabular-nums text-muted-foreground">
                                {matches.length.toLocaleString()} matching
                            </span>
                        </div>
                        {packagesLoading && matches.length === 0 && (
                            <div className="px-3 py-2">
                                <p className="text-xs text-muted-foreground">Loading packages…</p>
                            </div>
                        )}
                        <div id={listBoxId} role="listbox" aria-label="Package suggestions"
                             className="max-h-64 overflow-y-auto overflow-x-hidden p-1">
                            {visibleSuggestions.map((option, index) => {
                                const isHighlighted = index === highlightIndex;
                                return (
                                    <Button key={option.name}
                                            type="button"
                                            variant="ghost"
                                            tabIndex={-1}
                                            id={`${listBoxId}-option-${index}`}
                                            role="option"
                                            aria-selected={isHighlighted}
                                            onClick={() => select(option.name)}
                                            className={cn(
                                                'h-auto w-full select-none justify-between gap-3 rounded-md px-2.5 py-2 ' +
                                                'text-left text-xs font-normal hover:bg-accent/60 hover:text-accent-foreground',
                                                isHighlighted && 'bg-accent text-accent-foreground',
                                            )}
                                    >
                                        <span className="min-w-0 truncate font-mono" title={option.name}>
                                            {option.name}
                                        </span>
                                        <span
                                            className="shrink-0 rounded bg-muted px-1.5 py-0.5 text-[11px] tabular-nums text-muted-foreground">
                                            {option.count.toLocaleString()}
                                        </span>
                                    </Button>
                                );
                            })}
                        </div>
                        {hiddenCount > 0 && (
                            <div className="border-t border-border/60 px-3 py-1.5">
                                <p className="text-[10px] text-muted-foreground">
                                    Showing the
                                    first {MAX_VISIBLE_SUGGESTIONS} of {matches.length.toLocaleString()} matching
                                    packages. Keep typing to narrow the list.
                                </p>
                            </div>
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
        </div>
    );
}
