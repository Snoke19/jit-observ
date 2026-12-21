import {describe, expect, it} from 'vitest';
import {type ShouldRevalidateFunctionArgs} from 'react-router';
import {shouldRevalidateMethodsPagination, shouldRevalidateMethodsRoute} from '@/app/shouldRevalidate.ts';
import {PAGINATION_QUERY_PARAMS} from '@/lib/pagination.ts';

const METHODS_URL = 'http://localhost/workspaces/ws-1/sessions/sess-1/methods';
const SESSION_URL = 'http://localhost/workspaces/ws-1/sessions/sess-1';
const SESSIONS_URL = 'http://localhost/workspaces/ws-1/sessions';

function argsOver(currentUrl: string, nextUrl: string, overrides: Partial<ShouldRevalidateFunctionArgs> = {}): ShouldRevalidateFunctionArgs {
    return {
        currentUrl: new URL(currentUrl),
        nextUrl: new URL(nextUrl),
        currentParams: {},
        nextParams: {},
        defaultShouldRevalidate: true,
        formMethod: undefined,
        formData: undefined,
        json: undefined,
        text: undefined,
        actionResult: undefined,
        actionStatus: undefined,
        ...overrides,
    };
}

describe('shouldRevalidateMethodsPagination', () => {
    describe('query-only changes on the exact Methods route', () => {
        it('suppresses revalidation on a pagination-only offset change', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=10&offset=10`),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation on a pagination-only limit change', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=20&offset=0`),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation when both limit and offset change together', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=20&offset=20`),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation when pagination changes with an unchanged package filter', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}?limit=10&offset=0&packageFilter=com.demo`,
                    `${METHODS_URL}?limit=20&offset=10&packageFilter=com.demo`,
                ),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation on a search-only change', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=10&offset=0&search=run`),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation on a package-filter-only change', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=10&offset=0&packageFilter=com.demo`),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation when search, package filter and pagination change together', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}?limit=10&offset=0`,
                    `${METHODS_URL}?limit=20&offset=20&search=run&packageFilter=com.demo`,
                ),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation for a query-only change regardless of param order', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}?offset=0&limit=10`,
                    `${METHODS_URL}?limit=10&offset=20`,
                ),
            );
            expect(result).toBe(false);
        });

        it('suppresses revalidation when the Methods URL has a trailing slash', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}/?limit=10&offset=0`, `${METHODS_URL}/?limit=10&offset=10`),
            );
            expect(result).toBe(false);
        });
    });

    describe('query-only changes on the exact Histogram route', () => {
        const HISTOGRAM_URL = 'http://localhost/workspaces/ws-1/sessions/sess-1/histogram';

        it('suppresses revalidation on a type change', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${HISTOGRAM_URL}?type=compilation-times`, `${HISTOGRAM_URL}?type=bytecode-size`),
            );
            expect(result).toBe(false);
        });
    });

    describe('scope of the optimization', () => {
        it('allows revalidation when the pathname changes (Methods to session overview)', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, SESSION_URL),
            );
            expect(result).toBe(true);
        });

        it('skips ancestor revalidation when navigating between Methods and method details', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}/method-1?limit=10&offset=0`),
            );
            expect(result).toBe(false);
        });

        it('preserves default for query-only changes on a method details page (exact Methods match only)', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}/method-1?limit=10&offset=0`,
                    `${METHODS_URL}/method-1?limit=10&offset=10`,
                ),
            );
            expect(result).toBe(true);
        });

        it('preserves defaultShouldRevalidate on a non-methods route even when pagination params are present', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${SESSIONS_URL}?limit=10&offset=0`,
                    `${SESSIONS_URL}?limit=10&offset=10`,
                ),
            );
            expect(result).toBe(true);
        });

        it('preserves default for a methods-like but non-matching pathname', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}-archive?limit=10&offset=0`,
                    `${METHODS_URL}-archive?limit=10&offset=10`,
                ),
            );
            expect(result).toBe(true);
        });

        it('preserves default for a malformed pathname with empty id segments', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    'http://localhost/workspaces//sessions//methods?limit=10&offset=0',
                    'http://localhost/workspaces//sessions//methods?limit=10&offset=10',
                ),
            );
            expect(result).toBe(true);
        });
    });

    describe('mutations', () => {
        it('allows revalidation on a form mutation even when only pagination changes', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}?limit=10&offset=0`,
                    `${METHODS_URL}?limit=10&offset=10`,
                    {formMethod: 'POST', formData: new FormData()},
                ),
            );
            expect(result).toBe(true);
        });

        it('allows revalidation on a fetcher JSON mutation', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}?limit=10&offset=0`,
                    `${METHODS_URL}?limit=10&offset=10`,
                    {formMethod: 'POST', json: {name: 'fresh-run'}, actionResult: {ok: true}, actionStatus: 200},
                ),
            );
            expect(result).toBe(true);
        });
    });

    describe('explicit revalidation and hash-only changes', () => {
        it('allows revalidation when the URL is unchanged (explicit same-URL revalidation)', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=10&offset=0`),
            );
            expect(result).toBe(true);
        });

        it('preserves default on a hash-only change instead of applying the Methods optimization', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=10&offset=0#row-5`),
            );
            expect(result).toBe(true);
        });

        it('returns false on a hash-only change when defaultShouldRevalidate is false', () => {
            const result = shouldRevalidateMethodsPagination(
                argsOver(
                    `${METHODS_URL}?limit=10&offset=0`,
                    `${METHODS_URL}?limit=10&offset=0#row-5`,
                    {defaultShouldRevalidate: false},
                ),
            );
            expect(result).toBe(false);
        });
    });

    it('does not suppress when defaultShouldRevalidate is false', () => {
        const result = shouldRevalidateMethodsPagination(
            argsOver(`${METHODS_URL}?limit=10&offset=0`, `${METHODS_URL}?limit=10&offset=10`, {
                defaultShouldRevalidate: false,
            }),
        );
        expect(result).toBe(false);
    });

    it('uses the registered pagination parameter names', () => {
        expect(PAGINATION_QUERY_PARAMS.limit).toBe('limit');
        expect(PAGINATION_QUERY_PARAMS.offset).toBe('offset');
    });
});

describe('shouldRevalidateMethodsRoute', () => {
    it('skips Methods loader revalidation when opening method details in the same session', () => {
        expect(shouldRevalidateMethodsRoute(
            argsOver(
                `${METHODS_URL}?search=run`,
                `${METHODS_URL}/method-1?search=run`,
                {
                    currentParams: {workspaceId: 'ws-1', sessionId: 'sess-1'},
                    nextParams: {workspaceId: 'ws-1', sessionId: 'sess-1', methodId: 'method-1'},
                },
            ),
        )).toBe(false);
    });

    it('skips Methods loader revalidation when returning from method details', () => {
        expect(shouldRevalidateMethodsRoute(
            argsOver(
                `${METHODS_URL}/method-1?search=run`,
                `${METHODS_URL}?search=run`,
                {
                    currentParams: {workspaceId: 'ws-1', sessionId: 'sess-1', methodId: 'method-1'},
                    nextParams: {workspaceId: 'ws-1', sessionId: 'sess-1'},
                },
            ),
        )).toBe(false);
    });

    it('allows revalidation when the workspace or session changes', () => {
        expect(shouldRevalidateMethodsRoute(
            argsOver(
                `${METHODS_URL}?search=run`,
                'http://localhost/workspaces/ws-1/sessions/sess-2/methods?search=run',
            ),
        )).toBe(true);
    });

    it('allows revalidation when search changes during method-details navigation', () => {
        expect(shouldRevalidateMethodsRoute(
            argsOver(
                `${METHODS_URL}?search=run`,
                `${METHODS_URL}/method-1?search=compile`,
            ),
        )).toBe(true);
    });

    it('allows explicit same-URL revalidation', () => {
        expect(shouldRevalidateMethodsRoute(
            argsOver(`${METHODS_URL}?search=run`, `${METHODS_URL}?search=run`),
        )).toBe(true);
    });

    it('allows revalidation for mutations', () => {
        expect(shouldRevalidateMethodsRoute(
            argsOver(
                `${METHODS_URL}?search=run`,
                `${METHODS_URL}/method-1?search=run`,
                {formMethod: 'POST', formData: new FormData()},
            ),
        )).toBe(true);
    });
});
