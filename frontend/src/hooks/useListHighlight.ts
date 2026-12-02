import {useState} from 'react';

export function useListHighlight<T>(items: readonly T[], getKey: (item: T) => string) {
    const [highlightedKey, setHighlightedKey] = useState<string | null>(null);
    const index = highlightedKey !== null ? items.findIndex(item => getKey(item) === highlightedKey) : -1;

    const moveNext = () => {
        if (items.length === 0) return;

        setHighlightedKey(getKey(items[index >= items.length - 1 ? 0 : index + 1]));
    };

    const movePrev = () => {
        if (items.length === 0) return;

        setHighlightedKey(getKey(items[index <= 0 ? items.length - 1 : index - 1]));
    };

    const clear = () => setHighlightedKey(null);

    return {highlightedKey, index, moveNext, movePrev, clear, setHighlightedKey};
}