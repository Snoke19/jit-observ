import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {useItemDialog} from '@/hooks/useItemDialog.ts';

type Thing = { id: string };

const thing: Thing = {id: 'a'};

describe('useItemDialog', () => {
    it('is closed by default with no item', () => {
        const {result} = renderHook(() => useItemDialog<Thing>());

        expect(result.current.isOpen).toBe(false);
        expect(result.current.item).toBeNull();
    });

    it('open() starts create mode: open with a null item', () => {
        const {result} = renderHook(() => useItemDialog<Thing>());

        act(() => result.current.open());

        // An open create dialog is distinguishable from a closed one even
        // though both have item === null.
        expect(result.current.isOpen).toBe(true);
        expect(result.current.item).toBeNull();
    });

    it('open(item) starts edit mode with the selected entity', () => {
        const {result} = renderHook(() => useItemDialog<Thing>());

        act(() => result.current.open(thing));

        expect(result.current.isOpen).toBe(true);
        expect(result.current.item).toBe(thing);
    });

    it('close() closes and clears the selected item', () => {
        const {result} = renderHook(() => useItemDialog<Thing>());

        act(() => result.current.open(thing));
        act(() => result.current.close());

        expect(result.current.isOpen).toBe(false);
        expect(result.current.item).toBeNull();
    });

    it('setOpen(true) preserves the current item, setOpen(false) clears it', () => {
        const {result} = renderHook(() => useItemDialog<Thing>());

        act(() => result.current.open(thing));
        act(() => result.current.setOpen(false));
        expect(result.current.item).toBeNull();

        act(() => result.current.open());
        act(() => result.current.setOpen(true));
        // Still create mode: open with no item stays itemless.
        expect(result.current.isOpen).toBe(true);
        expect(result.current.item).toBeNull();
    });

    it('reopening with another item replaces the selection', () => {
        const other: Thing = {id: 'b'};
        const {result} = renderHook(() => useItemDialog<Thing>());

        act(() => result.current.open(thing));
        act(() => result.current.open(other));

        expect(result.current.item).toBe(other);
    });
});
