import {describe, expect, it} from 'vitest';
import {
    DEFAULT_SORT_DIRECTIONS,
    nextMethodsSort,
    parseMethodsSort,
    toggleMethodsSort,
} from '@/features/workbench/methods/methodsSort.ts';

describe('parseMethodsSort', () => {
    it('returns null when sort is absent or unknown', () => {
        expect(parseMethodsSort(new URLSearchParams())).toBeNull();
        expect(parseMethodsSort(new URLSearchParams('sort=unknown&direction=desc'))).toBeNull();
    });

    it('trims the sort key and defaults a missing or unknown direction to ascending', () => {
        expect(parseMethodsSort(new URLSearchParams('sort=+level+'))).toEqual({key: 'level', direction: 'asc'});
        expect(parseMethodsSort(new URLSearchParams('sort=iicount&direction=bogus')))
            .toEqual({key: 'iicount', direction: 'asc'});
    });

    it('normalizes an explicit direction', () => {
        expect(parseMethodsSort(new URLSearchParams('sort=iicount&direction=DESC')))
            .toEqual({key: 'iicount', direction: 'desc'});
        expect(parseMethodsSort(new URLSearchParams('sort=compileId&direction=asc')))
            .toEqual({key: 'compileId', direction: 'asc'});
    });
});

describe('nextMethodsSort', () => {
    it('uses the column default direction when switching columns', () => {
        expect(nextMethodsSort(null, 'compileId')).toEqual({
            key: 'compileId',
            direction: DEFAULT_SORT_DIRECTIONS.compileId,
        });
        expect(nextMethodsSort({key: 'compileId', direction: 'desc'}, 'iicount')).toEqual({
            key: 'iicount',
            direction: 'desc',
        });
        expect(nextMethodsSort({key: 'iicount', direction: 'desc'}, 'method')).toEqual({
            key: 'method',
            direction: 'asc',
        });
    });

    it('reverses direction when toggling the active column', () => {
        expect(nextMethodsSort({key: 'iicount', direction: 'desc'}, 'iicount'))
            .toEqual({key: 'iicount', direction: 'asc'});
        expect(nextMethodsSort({key: 'iicount', direction: 'asc'}, 'iicount'))
            .toEqual({key: 'iicount', direction: 'desc'});
    });
});

describe('toggleMethodsSort', () => {
    it('sets sort params, keeps filters and page size, and resets the offset', () => {
        const next = toggleMethodsSort(
            new URLSearchParams('packageFilter=com.demo&search=run&limit=20&offset=40'),
            null,
            'level',
        );

        expect(next.get('sort')).toBe('level');
        expect(next.get('direction')).toBe('desc');
        expect(next.get('packageFilter')).toBe('com.demo');
        expect(next.get('search')).toBe('run');
        expect(next.get('limit')).toBe('20');
        expect(next.has('offset')).toBe(false);
    });
});
