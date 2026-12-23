import {type KeyboardEvent, useRef, useState} from 'react';
import type {PackageOption} from '@/lib/api/types.ts';
import {useDebouncedApply} from '@/hooks/useDebouncedApply.ts';

const MAX_VISIBLE_SUGGESTIONS = 50;
const SEARCH_APPLY_DEBOUNCE_MS = 300;

interface UseMethodsFilterComboboxOptions {
    appliedQuery: string;
    onApplyQuery: (value: string) => void;
    packages: readonly PackageOption[];
    packagesLoading: boolean;
    packagesLoaded: boolean;
    selected: readonly string[];
    onSelect: (token: string) => void;
    onRemove: (token: string) => void;
    onClear: () => void;
}

function matchPackages(
    packages: readonly PackageOption[],
    draft: string,
    selected: readonly string[],
): PackageOption[] {
    const needle = draft.trim().toLowerCase();
    const selectedSet = new Set(selected);
    return packages.filter(o => !selectedSet.has(o.name) && (needle === '' || o.name.toLowerCase().includes(needle)));
}

export function useMethodsFilterCombobox({
                                             appliedQuery,
                                             onApplyQuery,
                                             packages,
                                             packagesLoading,
                                             packagesLoaded,
                                             selected,
                                             onSelect,
                                             onRemove,
                                             onClear,
                                         }: UseMethodsFilterComboboxOptions) {
    const inputRef = useRef<HTMLInputElement>(null);
    const [open, setOpen] = useState(false);
    const [highlightedName, setHighlightedName] = useState<string | null>(null);

    const {draft, setDraft, applyNow: applyDraft, reset: resetDraft, cancel: cancelApply} =
        useDebouncedApply(appliedQuery, onApplyQuery, SEARCH_APPLY_DEBOUNCE_MS);

    const matches = matchPackages(packages, draft, selected);
    const visible = matches.slice(0, MAX_VISIBLE_SUGGESTIONS);
    const highlightIndex = highlightedName === null ? -1 : visible.findIndex(o => o.name === highlightedName);
    const popoverOpen = open && (packagesLoading || !packagesLoaded || matches.length > 0);

    function close() {
        setOpen(false);
        setHighlightedName(null);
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
        setHighlightedName(null);
        setOpen(packagesLoading || !packagesLoaded || matchPackages(packages, value, selected).length > 0);
    }

    function handleClick() {
        if (matches.length > 0 || packagesLoading || !packagesLoaded) setOpen(true);
    }

    function moveHighlight(direction: 1 | -1) {
        if (visible.length === 0) return;
        if (!open) {
            setOpen(true);
            setHighlightedName(visible[direction === 1 ? 0 : visible.length - 1]?.name ?? null);
            return;
        }
        const next = highlightIndex < 0
            ? (direction === 1 ? 0 : visible.length - 1)
            : (highlightIndex + direction + visible.length) % visible.length;
        setHighlightedName(visible[next].name);
    }

    function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
        switch (event.key) {
            case 'ArrowDown':
                event.preventDefault();
                moveHighlight(1);
                break;
            case 'ArrowUp':
                event.preventDefault();
                moveHighlight(-1);
                break;
            case 'Enter': {
                event.preventDefault();
                const trimmed = draft.trim();
                const exact = trimmed ? packages.find(o => o.name === trimmed) : undefined;
                if (highlightIndex >= 0) select(visible[highlightIndex].name);
                else if (exact && !selected.includes(exact.name)) select(exact.name);
                else if (exact) close();
                else if (trimmed && visible.length > 0) select(visible[0].name);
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

    return {
        inputRef,
        draft,
        matches,
        visible,
        highlightIndex,
        popoverOpen,
        close,
        select,
        removePackage,
        handleClear,
        handleQueryChange,
        handleClick,
        handleKeyDown,
    };
}