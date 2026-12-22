import type {KeyboardEvent} from 'react';
import {useId, useRef, useState} from 'react';
import {Search, X} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {InputGroup, InputGroupAddon, InputGroupButton, InputGroupInput} from '@/components/ui/input-group.tsx';
import type {PackageOption} from '@/lib/api/types.ts';
import {useDebouncedApply} from '@/hooks/useDebouncedApply.ts';
import {useListHighlight} from '@/hooks/useListHighlight.ts';
import {PackageSuggestionsPopover} from './PackageSuggestionsPopover.tsx';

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
};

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
                                   }: MethodsFilterInputProps) {
    const containerRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const listBoxId = useId();
    const [open, setOpen] = useState(false);

    const {draft, setDraft, applyNow: applyDraft, reset: resetDraft, cancel: cancelApply} =
        useDebouncedApply(appliedQuery, onApplyQuery, SEARCH_APPLY_DEBOUNCE_MS);

    const matches = getMatchingPackages(packages, draft, selected);
    const visibleSuggestions = matches.slice(0, MAX_VISIBLE_SUGGESTIONS);
    const {index: highlightIndex, moveNext, movePrev, clear: clearHighlight, setHighlightedKey} =
        useListHighlight(visibleSuggestions, o => o.name);

    const popoverOpen = open && (packagesLoading || matches.length > 0);

    function close() {
        setOpen(false);
        clearHighlight();
    }

    function select(name: string) {
        cancelApply();
        onSelect(name);
        resetDraft();
        close();
        inputRef.current?.focus();
    }

    function removePackage(token: string) {
        cancelApply();
        setDraft(appliedQuery);
        onRemove(token);
        inputRef.current?.focus();
    }

    function handleClear() {
        resetDraft();
        onClear();
        inputRef.current?.focus();
    }

    function handleQueryChange(value: string) {
        setDraft(value);
        clearHighlight();
        setOpen(packagesLoading || getMatchingPackages(packages, value, selected).length > 0);
    }

    function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
        switch (event.key) {
            case 'ArrowDown':
                event.preventDefault();
                if (visibleSuggestions.length === 0) return;
                if (!open) {
                    setOpen(true);
                    setHighlightedKey(visibleSuggestions[0]?.name ?? null);
                    return;
                }
                moveNext();

                break;
            case 'ArrowUp':
                event.preventDefault();
                if (visibleSuggestions.length === 0) return;
                if (!open) {
                    setOpen(true);
                    setHighlightedKey(visibleSuggestions.at(-1)?.name ?? null);
                    return;
                }
                movePrev();

                break;
            case 'Enter': {
                event.preventDefault();
                const trimmed = draft.trim();
                const exact = trimmed ? packages.find(o => o.name === trimmed) : undefined;
                if (highlightIndex >= 0) select(visibleSuggestions[highlightIndex].name);
                else if (exact && !selected.includes(exact.name)) select(exact.name);
                else if (exact) close();
                else if (trimmed && visibleSuggestions.length > 0) select(visibleSuggestions[0].name);
                else applyDraft();

                break;
            }
            case 'Backspace':
                if (!draft && selected.length > 0) removePackage(selected[selected.length - 1]);

                break;
            case 'Escape':
                if (open) {
                    event.preventDefault();
                    close();
                }

                break;
        }
    }

    return (
        <div ref={containerRef} className="relative w-full min-w-0">
            <InputGroup
                className={`h-auto min-h-9 flex-wrap gap-1.5 px-2 py-1 bg-background ${popoverOpen ? 'border-ring' : ''}`}>
                <InputGroupAddon><Search className="size-3.5 text-muted-foreground"/></InputGroupAddon>
                {selected.map(token => (
                    <Badge key={token} variant="outline"
                           className="min-w-0 max-w-64 rounded-md border-border/70 bg-muted/70 hover:border-border hover:bg-muted">
                        <span className="min-w-0 truncate font-mono text-foreground" title={token}>{token}</span>
                        <button type="button" title={`Remove package ${token}`}
                                className="shrink-0 rounded-sm p-0.5 text-muted-foreground transition-colors
                                hover:bg-background hover:text-foreground focus-visible:outline-none
                                focus-visible:ring-2 focus-visible:ring-ring"
                                onClick={() => removePackage(token)}>
                            <X className="size-3"/>
                        </button>
                    </Badge>
                ))}
                <InputGroupInput
                    ref={inputRef}
                    value={draft}
                    onChange={e => handleQueryChange(e.target.value)}
                    onClick={() => {
                        if (matches.length > 0 || packagesLoading) setOpen(true);
                    }}
                    onKeyDown={handleKeyDown}
                    placeholder="Search or filter by package..."
                    autoComplete="off"
                    spellCheck={false}
                    className="h-6 min-w-32 px-1 font-mono text-xs text-foreground placeholder:font-sans placeholder:text-muted-foreground"
                />
                {(draft !== '' || selected.length > 0) && (
                    <InputGroupButton size="icon-xs" title="Clear filters" onClick={handleClear}>
                        <X/>
                    </InputGroupButton>
                )}
                <InputGroupAddon align="inline-end" className="text-xs">{countVisible}</InputGroupAddon>
            </InputGroup>
            <PackageSuggestionsPopover
                anchorRef={containerRef}
                open={popoverOpen}
                onOpenChange={close}
                loading={packagesLoading}
                matches={matches}
                visible={visibleSuggestions}
                listBoxId={listBoxId}
                highlightIndex={highlightIndex}
                onSelect={select}
            />
        </div>
    );
}

function getMatchingPackages(packages: readonly PackageOption[], draft: string, selected: readonly string[]) {
    const needle = draft.trim().toLowerCase();
    const selectedSet = new Set(selected);
    return packages.filter(o => !selectedSet.has(o.name) && (needle === '' || o.name.toLowerCase().includes(needle)));
}