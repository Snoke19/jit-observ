import {describe, expect, it} from 'vitest';
import {
    PAGINATION_DEFAULT_LIMIT,
    PAGINATION_MAX_LIMIT,
    parsePageRequest,
    withoutPage,
    withPage,
    withPageSize,
} from '@/lib/pagination.ts';

describe('parsePageRequest', () => {
    it('uses defaults when pagination params are absent or invalid', () => {
        expect(parsePageRequest(new URLSearchParams())).toEqual({limit: PAGINATION_DEFAULT_LIMIT, offset: 0});
        expect(parsePageRequest(new URLSearchParams('limit=abc&offset=1.5'))).toEqual({
            limit: PAGINATION_DEFAULT_LIMIT,
            offset: 0,
        });
    });

    it('clamps limit to 1..max and aligns offset to the page boundary', () => {
        expect(parsePageRequest(new URLSearchParams('limit=0&offset=-10'))).toEqual({limit: 1, offset: 0});
        expect(parsePageRequest(new URLSearchParams(`limit=9999&offset=25`))).toEqual({
            limit: PAGINATION_MAX_LIMIT,
            offset: 0,
        });
        expect(parsePageRequest(new URLSearchParams('limit=10&offset=27'))).toEqual({limit: 10, offset: 20});
    });
});

describe('pagination URL helpers', () => {
    it('withPage writes limit and offset for pages after the first', () => {
        const next = withPage(new URLSearchParams('search=run'), 2, 20);

        expect(next.get('search')).toBe('run');
        expect(next.get('limit')).toBe('20');
        expect(next.get('offset')).toBe('40');
    });

    it('withPage removes offset on the first page', () => {
        const next = withPage(new URLSearchParams('limit=20&offset=40'), 0, 20);

        expect(next.get('limit')).toBe('20');
        expect(next.has('offset')).toBe(false);
    });

    it('withPageSize sets the page size and returns to the first page', () => {
        const next = withPageSize(new URLSearchParams('limit=10&offset=30&search=run'), 50);

        expect(next.get('limit')).toBe('50');
        expect(next.has('offset')).toBe(false);
        expect(next.get('search')).toBe('run');
    });

    it('withoutPage removes only offset', () => {
        const next = withoutPage(new URLSearchParams('limit=10&offset=30&search=run'));

        expect(next.get('limit')).toBe('10');
        expect(next.get('search')).toBe('run');
        expect(next.has('offset')).toBe(false);
    });
});
