import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {usePaginatedList} from '@/hooks/usePaginatedList.ts';

describe('usePaginatedList', () => {
    it('initializes with page 0 and slices first page', () => {
        const items = [1, 2, 3, 4, 5];
        const {result} = renderHook(() => usePaginatedList(items, 2));

        expect(result.current.page).toBe(0);
        expect(result.current.pageCount).toBe(3);
        expect(result.current.start).toBe(0);
        expect(result.current.visible).toEqual([1, 2]);
    });

    it('navigates to next page', () => {
        const items = [1, 2, 3, 4, 5];
        const {result} = renderHook(() => usePaginatedList(items, 2));

        act(() => result.current.setPage(1));
        expect(result.current.page).toBe(1);
        expect(result.current.start).toBe(2);
        expect(result.current.visible).toEqual([3, 4]);

        act(() => result.current.setPage(p => p + 1));
        expect(result.current.page).toBe(2);
        expect(result.current.start).toBe(4);
        expect(result.current.visible).toEqual([5]);
    });

    it('resets page to 0 when items array changes', () => {
        let items = [1, 2, 3, 4, 5];
        const {result, rerender} = renderHook(() => usePaginatedList(items, 2));

        act(() => result.current.setPage(2));
        expect(result.current.page).toBe(2);

        items = [10, 20, 30];
        rerender();

        expect(result.current.page).toBe(0);
        expect(result.current.visible).toEqual([10, 20]);
    });

    it('handles unmemoized arrays on every render without infinite loops', () => {
        const {result, rerender} = renderHook(() => usePaginatedList([1, 2, 3], 2));

        expect(result.current.page).toBe(0);
        expect(result.current.visible).toEqual([1, 2]);

        rerender();
        expect(result.current.page).toBe(0);
        expect(result.current.visible).toEqual([1, 2]);
    });

    it('clamps page within bounds', () => {
        const items = [1, 2];
        const {result} = renderHook(() => usePaginatedList(items, 2));

        act(() => result.current.setPage(10));
        expect(result.current.page).toBe(0);
    });

    it('handles empty list safely', () => {
        const {result} = renderHook(() => usePaginatedList([], 10));

        expect(result.current.page).toBe(0);
        expect(result.current.pageCount).toBe(1);
        expect(result.current.visible).toEqual([]);
    });
});
