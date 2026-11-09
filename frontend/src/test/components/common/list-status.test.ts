import {describe, expect, it, vi} from 'vitest';
import {resolveListStatus, shouldShowListTable} from '@/components/common/status-panel/list-status';

describe('resolveListStatus', () => {
    it('returns ready when no candidates are supplied', () => {
        expect(resolveListStatus()).toEqual({state: 'ready'});
    });

    it('returns ready when all candidates are undefined', () => {
        expect(resolveListStatus(undefined, undefined)).toEqual({state: 'ready'});
    });

    it('returns the loading state when loading is true', () => {
        const onRetry = vi.fn();
        expect(
            resolveListStatus(
                {state: 'loading', loadingText: 'Loading...'},
                {state: 'error', message: 'boom', onRetry},
                {state: 'empty'},
                {state: 'no-results'},
            ),
        ).toEqual({state: 'loading', loadingText: 'Loading...'});
    });

    it('returns the error state when loading is false but there is an error', () => {
        const onRetry = vi.fn();
        expect(
            resolveListStatus(
                undefined,
                {state: 'error', message: 'boom', onRetry},
                {state: 'empty'},
                {state: 'no-results'},
            ),
        ).toEqual({state: 'error', message: 'boom', onRetry});
    });

    it('returns empty when the dataset is empty and there is no error/loading', () => {
        expect(
            resolveListStatus(undefined, undefined, {state: 'empty'}),
        ).toEqual({state: 'empty'});
    });

    it('returns no-results when dataset is non-empty but the filtered view is empty', () => {
        expect(
            resolveListStatus(
                undefined,
                undefined,
                undefined,
                {state: 'no-results'},
            ),
        ).toEqual({state: 'no-results'});
    });

    it('respects the documented priority: loading > error > empty > no-results > ready', () => {
        const onRetry = vi.fn();
        // All four flags true at once — loading wins.
        expect(
            resolveListStatus(
                {state: 'loading', loadingText: 'L'},
                {state: 'error', message: 'E', onRetry},
                {state: 'empty'},
                {state: 'no-results'},
            ).state,
        ).toBe('loading');

        // Error wins over empty and no-results.
        expect(
            resolveListStatus(
                undefined,
                {state: 'error', message: 'E', onRetry},
                {state: 'empty'},
                {state: 'no-results'},
            ).state,
        ).toBe('error');

        // Empty wins over no-results.
        expect(
            resolveListStatus(
                undefined,
                undefined,
                {state: 'empty'},
                {state: 'no-results'},
            ).state,
        ).toBe('empty');

        // No-results wins over ready.
        expect(
            resolveListStatus(
                undefined,
                undefined,
                undefined,
                {state: 'no-results'},
            ).state,
        ).toBe('no-results');
    });

    it('treats an empty dataset without an active filter as empty, not no-results', () => {
        // isEmpty=true means zero source rows; countSessions=0 but no filter -> empty.
        const result = resolveListStatus(
            undefined,
            undefined,
            {state: 'empty'},
            {state: 'no-results'},
        );
        expect(result.state).toBe('empty');
    });

    it('shows no-results (not empty) when data exists but the filter matches nothing', () => {
        // Source rows present (isEmpty=false), filtered rows zero -> no-results.
        const result = resolveListStatus(
            undefined,
            undefined,
            undefined,
            {state: 'no-results'},
        );
        expect(result.state).toBe('no-results');
    });

    it('skips undefined candidates and returns the first defined one', () => {
        expect(
            resolveListStatus(
                undefined,
                undefined,
                {state: 'no-results'},
            ).state,
        ).toBe('no-results');
    });
});

describe('shouldShowListTable', () => {
    it('returns true only for the ready state', () => {
        expect(shouldShowListTable({state: 'ready'})).toBe(true);
        expect(shouldShowListTable({state: 'loading', loadingText: 'L'})).toBe(false);
        expect(shouldShowListTable({state: 'error', message: 'e', onRetry: vi.fn()})).toBe(false);
        expect(shouldShowListTable({state: 'empty'})).toBe(false);
        expect(shouldShowListTable({state: 'no-results'})).toBe(false);
    });
});
