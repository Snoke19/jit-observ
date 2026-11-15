import {act, renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';
import {joinSearchParts, useFilter} from '@/hooks/useFilter.ts';

type Item = { id: string; name: string; note: string | null };

const items: Item[] = [
    {id: 'a', name: 'alpha', note: 'first'},
    {id: 'b', name: 'beta', note: null},
];

describe('joinSearchParts', () => {
    it('joins non-blank parts with a space', () => {
        expect(joinSearchParts('alpha', 'first')).toBe('alpha first');
    });

    it('drops nullish and blank parts', () => {
        expect(joinSearchParts('alpha', null, undefined, '   ', 'beta')).toBe('alpha beta');
    });

    it('returns an empty string when every part is missing', () => {
        expect(joinSearchParts(null, undefined, '  ')).toBe('');
    });
});

describe('useFilter', () => {
    it('filters by the search text, case-insensitively', () => {
        const {result} = renderHook(() => useFilter(items, (item) => item.name));

        act(() => result.current.setFilterQuery('ALP'));

        expect(result.current.visibleItems).toEqual([items[0]]);
    });

    it('treats nullish search text as empty instead of crashing', () => {
        const {result} = renderHook(() =>
            useFilter(items, (item) => (item.id === 'b' ? null : item.name)),
        );

        act(() => result.current.setFilterQuery('beta'));
        // beta's search text is null — it cannot match, but it must not throw.
        expect(result.current.visibleItems).toEqual([]);

        act(() => result.current.setFilterQuery(''));
        expect(result.current.visibleItems).toEqual(items);
    });

    it('returns all items when the query is blank', () => {
        const {result} = renderHook(() => useFilter(items, (item) => item.name));

        act(() => result.current.setFilterQuery('   '));

        expect(result.current.visibleItems).toEqual(items);
    });
});
