import type {KeyboardEvent} from 'react';
import {useEffect, useId, useMemo, useRef, useState} from 'react';
import {Package, X} from 'lucide-react';
import {cn} from 'cn';
import {Badge} from '@/components/ui/badge.tsx';
import {InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput} from '@/components/ui/input-group.tsx';
import {Popover, PopoverContent} from '@/components/ui/popover.tsx';
import type {PackageOption} from '@/lib/api/types.ts';

type PackageTokenInputProps = {
    /** Packages derived from the currently loaded methods (name + match count). */
    packages: readonly PackageOption[];
    /** Selected package tokens, managed by the parent. */
    selected: readonly string[];
    onSelect: (token: string) => void;
    onRemove: (token: string) => void;
    onClear: () => void;
};

/**
 * Compact package token filter: chips for the selected packages plus a
 * combobox input with an autocomplete listbox of packages from the loaded
 * data. Suggestions use plain prefix matching while typing; the parent owns
 * the tokens, so duplicates and whitespace are rejected at one place.
 *
 * Built from the shared primitives: InputGroup (container, icon, input),
 * Popover (suggestions), Badge for the chips.
 */
export function PackageTokenInput({packages, selected, onSelect, onRemove, onClear}: PackageTokenInputProps) {
    const [typed, setTyped] = useState('');
    const [open, setOpen] = useState(false);
    // The highlight is tracked by name, so it degrades to "nothing highlighted"
    // automatically whenever the suggestion list changes.
    const [highlighted, setHighlighted] = useState<string | null>(null);

    const containerRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const listboxId = useId();

    const suggestions = useMemo(() => {
        const needle = typed.trim().toLowerCase();
        return packages.filter(option =>
            !selected.includes(option.name)
            && (needle === '' || option.name.toLowerCase().startsWith(needle)));
    }, [packages, typed, selected]);

    const highlightIndex = suggestions.findIndex(option => option.name === highlighted);

    // Keep the highlighted suggestion visible during keyboard navigation.
    useEffect(() => {
        if (!open || highlightIndex < 0) return;

        document
            .getElementById(`${listboxId}-option-${highlightIndex}`)
            // scrollIntoView is unimplemented in jsdom; browsers always have it.
            ?.scrollIntoView?.({block: 'nearest'});
    }, [highlightIndex, listboxId, open]);

    const close = () => {
        setOpen(false);
        setHighlighted(null);
    };

    const select = (value: string) => {
        const token = value.trim();
        if (!token) return;

        onSelect(token);
        setTyped('');
        close();
        inputRef.current?.focus();
    };

    const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
        switch (event.key) {
            case 'ArrowDown': {
                event.preventDefault();
                if (!open) {
                    setOpen(true);
                    setHighlighted(suggestions[0]?.name ?? null);
                    return;
                }
                if (suggestions.length === 0) return;

                const nextIndex = highlightIndex >= suggestions.length - 1 ? 0 : highlightIndex + 1;
                setHighlighted(suggestions[nextIndex].name);
                break;
            }
            case 'ArrowUp': {
                event.preventDefault();
                if (!open) {
                    setOpen(true);
                    setHighlighted(suggestions.at(-1)?.name ?? null);
                    return;
                }
                if (suggestions.length === 0) return;

                const previousIndex = highlightIndex <= 0 ? suggestions.length - 1 : highlightIndex - 1;
                setHighlighted(suggestions[previousIndex].name);
                break;
            }
            case 'Enter': {
                event.preventDefault();
                // With a highlighted suggestion Enter selects it; otherwise the
                // typed value is added when it is a non-empty package filter.
                const token = highlightIndex >= 0 ? suggestions[highlightIndex].name : typed.trim();
                if (token) select(token);
                break;
            }
            case 'Backspace': {
                if (!typed && selected.length > 0) {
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
        <div ref={containerRef} role="group" aria-label="Package filters" className="relative w-90 min-w-0 max-w-md">
            <InputGroup
                className={cn(
                    'h-auto min-h-9 flex-wrap gap-1.5 px-2 py-1',
                    'bg-background',
                    open && 'border-ring',
                )}
            >
                <InputGroupAddon>
                    <Package aria-hidden="true" className="size-3.5 text-muted-foreground"/>
                </InputGroupAddon>

                {selected.map(token => (
                    <Badge
                        key={token}
                        variant="outline"
                        className="min-w-0 max-w-64 rounded-md border-border/70 bg-muted/70 hover:border-border hover:bg-muted"
                    >
                        <span className="min-w-0 truncate font-mono text-foreground" title={token}>{token}</span>
                        <button
                            type="button"
                            aria-label={`Remove package ${token}`}
                            title={`Remove ${token}`}
                            className="shrink-0 rounded-sm p-0.5 text-muted-foreground transition-colors hover:bg-background hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                            onClick={() => onRemove(token)}
                        >
                            <X className="size-3"/>
                        </button>
                    </Badge>
                ))}

                <InputGroupInput
                    ref={inputRef}
                    value={typed}
                    onChange={event => {
                        setTyped(event.target.value);
                        setHighlighted(null);
                        setOpen(true);
                    }}
                    onClick={() => setOpen(true)}
                    onKeyDown={handleKeyDown}
                    placeholder={selected.length > 0 ? 'Add package...' : 'Filter by package...'}
                    autoComplete="off"
                    spellCheck={false}
                    role="combobox"
                    aria-expanded={open}
                    aria-controls={open ? listboxId : undefined}
                    aria-autocomplete="list"
                    aria-activedescendant={
                        open && highlightIndex >= 0 ? `${listboxId}-option-${highlightIndex}` : undefined
                    }
                    aria-label="Filter by package"
                    className="h-6 min-w-32 px-1 font-mono text-xs text-foreground placeholder:font-sans placeholder:text-muted-foreground"
                />

                {selected.length > 0 && (
                    <InputGroupButton
                        size="icon-xs"
                        aria-label="Clear all package filters"
                        title="Clear all filters"
                        onClick={onClear}
                    >
                        <X/>
                    </InputGroupButton>
                )}
            </InputGroup>

            <Popover open={open} onOpenChange={nextOpen => !nextOpen && close()}>
                <PopoverContent
                    anchor={containerRef}
                    sideOffset={5}
                    className="p-0"
                    initialFocus={false}
                >
                    <div className="flex h-full w-full flex-col overflow-hidden">
                        <div className="flex items-center justify-between border-b border-border/60 px-3 py-2">
                            <span className="text-xs font-medium text-muted-foreground">Packages</span>
                            <span className="text-xs tabular-nums text-muted-foreground">
                                {packages.length === 0 ? 'No packages' : `${suggestions.length} matching`}
                            </span>
                        </div>

                        <div
                            id={listboxId}
                            role="listbox"
                            aria-label="Available packages"
                            className="max-h-64 overflow-y-auto overflow-x-hidden p-1"
                        >
                            {suggestions.length > 0 ? (
                                suggestions.map((option, index) => {
                                    const isHighlighted = index === highlightIndex;
                                    return (
                                        <button
                                            key={option.name}
                                            type="button"
                                            tabIndex={-1}
                                            id={`${listboxId}-option-${index}`}
                                            role="option"
                                            aria-selected={isHighlighted}
                                            onClick={() => select(option.name)}
                                            className={cn(
                                                'flex w-full cursor-pointer select-none items-center justify-between gap-3 rounded-md px-2.5 py-2 text-left text-xs outline-none hover:bg-accent/60',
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
                                        </button>
                                    );
                                })
                            ) : (
                                <div className="py-6 text-center text-xs text-muted-foreground">
                                    <p>
                                        {packages.length === 0
                                            ? 'No packages in this session.'
                                            : typed.trim()
                                                ? 'No matching packages.'
                                                : 'All packages are selected.'}
                                    </p>
                                    {typed.trim() && packages.length > 0 && (
                                        <p className="mt-1 text-[11px] text-muted-foreground">
                                            Press Enter to add this package prefix.
                                        </p>
                                    )}
                                </div>
                            )}
                        </div>

                        <div className="border-t border-border/60 px-3 py-1.5">
                            <p className="text-[10px] text-muted-foreground">
                                <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">↑</kbd>
                                {' '}
                                <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">↓</kbd>
                                {' '}to navigate
                                <span className="mx-1.5">·</span>
                                <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">Enter</kbd>
                                {' '}to select
                                <span className="mx-1.5">·</span>
                                <kbd className="rounded border border-border bg-muted px-1 py-0.5 font-mono">Esc</kbd>
                                {' '}to close
                            </p>
                        </div>
                    </div>
                </PopoverContent>
            </Popover>
        </div>
    );
}
