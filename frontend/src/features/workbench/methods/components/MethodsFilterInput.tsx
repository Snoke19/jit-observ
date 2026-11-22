import type {KeyboardEvent, ReactNode} from 'react';
import {useCallback, useEffect, useId, useMemo, useRef, useState} from 'react';
import {Search, X} from 'lucide-react';
import {cn} from 'cn';
import {Badge} from '@/components/ui/badge.tsx';
import {Button} from '@/components/ui/button.tsx';
import {InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput} from '@/components/ui/input-group.tsx';
import {Popover, PopoverContent} from '@/components/ui/popover.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

type MethodsFilterInputProps = {
    query: string;
    onQueryChange: (value: string) => void;
    packages: readonly PackageOption[];
    selected: readonly string[];
    onSelect: (token: string) => void;
    onRemove: (token: string) => void;
    onClear: () => void;
    countVisible: number;
    countTotal: number;
};

function matchesQuery(option: PackageOption, needle: string, selected: readonly string[]): boolean {
    if (selected.includes(option.name)) return false;
    return needle === '' || option.name.toLowerCase().startsWith(needle);
}

function Kbd({children}: { children: ReactNode }) {
    return <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">{children}</kbd>;
}

export function MethodsFilterInput({
                                       query,
                                       onQueryChange,
                                       packages,
                                       selected,
                                       onSelect,
                                       onRemove,
                                       onClear,
                                       countVisible,
                                       countTotal,
                                   }: MethodsFilterInputProps) {

    const [open, setOpen] = useState(false);
    const [highlighted, setHighlighted] = useState<string | null>(null);

    const containerRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const listBoxId = useId();

    const suggestions = useMemo(() => {
        const needle = query.trim().toLowerCase();
        return packages.filter(option => matchesQuery(option, needle, selected));
    }, [packages, query, selected]);

    const highlightIndex = suggestions.findIndex(option => option.name === highlighted);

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
        if (!token) return;

        onSelect(token);
        close();
        inputRef.current?.focus();
    }, [onSelect, close]);

    const handleQueryChange = useCallback((value: string) => {
        onQueryChange(value);
        setHighlighted(null);
        const needle = value.trim().toLowerCase();
        setOpen(packages.some(option => matchesQuery(option, needle, selected)));
    }, [packages, selected, onQueryChange]);

    const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
        switch (event.key) {
            case 'ArrowDown': {
                event.preventDefault();
                if (suggestions.length === 0) return;
                if (!open) {
                    setOpen(true);
                    setHighlighted(suggestions[0]?.name ?? null);
                    return;
                }

                const nextIndex = highlightIndex >= suggestions.length - 1 ? 0 : highlightIndex + 1;
                setHighlighted(suggestions[nextIndex].name);
                break;
            }
            case 'ArrowUp': {
                event.preventDefault();
                if (suggestions.length === 0) return;
                if (!open) {
                    setOpen(true);
                    setHighlighted(suggestions.at(-1)?.name ?? null);
                    return;
                }

                const previousIndex = highlightIndex <= 0 ? suggestions.length - 1 : highlightIndex - 1;
                setHighlighted(suggestions[previousIndex].name);
                break;
            }
            case 'Enter': {
                event.preventDefault();
                if (highlightIndex >= 0) {
                    select(suggestions[highlightIndex].name);
                    break;
                }

                const exact = packages.find(option =>
                    option.name === query.trim() && !selected.includes(option.name));
                if (exact) {
                    select(exact.name);
                } else if (open) {
                    close();
                }

                break;
            }
            case 'Backspace': {
                if (!query && selected.length > 0) {
                    onRemove(selected[selected.length - 1]);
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
    };

    return (
        <div ref={containerRef} className="relative w-full min-w-0">
            <InputGroup
                className={cn('h-auto min-h-9 flex-wrap gap-1.5 px-2 py-1', 'bg-background', open && 'border-ring',)}>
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
                                onClick={() => onRemove(token)}>
                            <X className="size-3"/>
                        </button>
                    </Badge>
                ))}
                <InputGroupInput
                    ref={inputRef}
                    value={query}
                    onChange={event => handleQueryChange(event.target.value)}
                    onClick={() => {
                        if (suggestions.length > 0) {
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
                {(query !== '' || selected.length > 0) && (
                    <InputGroupButton size="icon-xs" aria-label="Clear filters" title="Clear filters"
                                      onClick={() => onClear()}>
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
                                {suggestions.length} matching
                            </span>
                        </div>
                        <div id={listBoxId} role="listbox" className="max-h-64 overflow-y-auto overflow-x-hidden p-1">
                            {suggestions.map((option, index) => {
                                const isHighlighted = index === highlightIndex;
                                return (
                                    <Button key={option.name}
                                            type="button"
                                            variant="ghost"
                                            tabIndex={-1}
                                            id={`${listBoxId}-option-${index}`}
                                            role="option"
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