import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useListHighlight} from '@/features/workbench/methods/hooks/useListHighlight.ts';

type Item = { id: string; label: string };

const ITEMS: Item[] = [
    {id: 'a', label: 'Alpha'},
    {id: 'b', label: 'Beta'},
    {id: 'c', label: 'Gamma'},
];

describe('useListHighlight', () => {
    it('starts with no highlighted item', () => {
        const {result} = renderHook(() => useListHighlight(ITEMS, item => item.id));

        expect(result.current.highlightedKey).toBeNull();
        expect(result.current.index).toBe(-1);
    });

    it('moveNext advances from -1 to first item and wraps around at the end', () => {
        const {result} = renderHook(() => useListHighlight(ITEMS, item => item.id));

        act(() => result.current.moveNext());
        expect(result.current.highlightedKey).toBe('a');
        expect(result.current.index).toBe(0);

        act(() => result.current.moveNext());
        expect(result.current.highlightedKey).toBe('b');
        expect(result.current.index).toBe(1);

        act(() => result.current.moveNext());
        expect(result.current.highlightedKey).toBe('c');
        expect(result.current.index).toBe(2);

        act(() => result.current.moveNext());
        expect(result.current.highlightedKey).toBe('a');
        expect(result.current.index).toBe(0);
    });

    it('movePrev wraps from -1 or 0 to the last item and steps backward', () => {
        const {result} = renderHook(() => useListHighlight(ITEMS, item => item.id));

        act(() => result.current.movePrev());
        expect(result.current.highlightedKey).toBe('c');
        expect(result.current.index).toBe(2);

        act(() => result.current.movePrev());
        expect(result.current.highlightedKey).toBe('b');
        expect(result.current.index).toBe(1);

        act(() => result.current.movePrev());
        expect(result.current.highlightedKey).toBe('a');
        expect(result.current.index).toBe(0);

        act(() => result.current.movePrev());
        expect(result.current.highlightedKey).toBe('c');
        expect(result.current.index).toBe(2);
    });

    it('does nothing on moveNext/movePrev when items is empty', () => {
        const {result} = renderHook(() => useListHighlight<Item>([], item => item.id));

        act(() => result.current.moveNext());
        expect(result.current.highlightedKey).toBeNull();
        expect(result.current.index).toBe(-1);

        act(() => result.current.movePrev());
        expect(result.current.highlightedKey).toBeNull();
        expect(result.current.index).toBe(-1);
    });

    it('clear resets highlightedKey and index, and setHighlightedKey updates them', () => {
        const {result} = renderHook(() => useListHighlight(ITEMS, item => item.id));

        act(() => result.current.setHighlightedKey('b'));
        expect(result.current.highlightedKey).toBe('b');
        expect(result.current.index).toBe(1);

        act(() => result.current.clear());
        expect(result.current.highlightedKey).toBeNull();
        expect(result.current.index).toBe(-1);
    });

    it('returns index -1 when the highlighted key is removed from items', () => {
        const {result, rerender} = renderHook(
            ({items}: { items: readonly Item[] }) => useListHighlight(items, item => item.id),
            {initialProps: {items: ITEMS}},
        );

        act(() => result.current.setHighlightedKey('b'));
        expect(result.current.index).toBe(1);

        rerender({items: [ITEMS[0], ITEMS[2]]});
        expect(result.current.index).toBe(-1);

        act(() => result.current.moveNext());
        expect(result.current.highlightedKey).toBe('a');
        expect(result.current.index).toBe(0);
    });
});
