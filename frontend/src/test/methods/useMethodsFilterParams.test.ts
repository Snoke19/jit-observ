import {describe, expect, it, vi} from 'vitest';
import {act, renderHook} from '@testing-library/react';
import {
    parsePackageTokens,
    useMethodsFilterParams,
} from '@/features/workbench/methods/hooks/useMethodsFilterParams.ts';

describe('parsePackageTokens', () => {
    it('returns empty array for null, undefined, and empty string', () => {
        expect(parsePackageTokens(null)).toEqual([]);
        expect(parsePackageTokens(undefined)).toEqual([]);
        expect(parsePackageTokens('')).toEqual([]);
        expect(parsePackageTokens('   ')).toEqual([]);
    });

    it('trims whitespace around tokens', () => {
        expect(parsePackageTokens('  com.observe  ,  java.util  ')).toEqual([
            'com.observe',
            'java.util',
        ]);
    });

    it('removes empty tokens from consecutive or trailing commas', () => {
        expect(parsePackageTokens('com.observe,,, , java.util,')).toEqual([
            'com.observe',
            'java.util',
        ]);
    });

    it('deduplicates tokens while preserving original order', () => {
        expect(
            parsePackageTokens('com.b, com.a, com.b, com.c, com.a, com.d'),
        ).toEqual(['com.b', 'com.a', 'com.c', 'com.d']);
    });

    it('handles arrays of tokens from duplicate URL parameters', () => {
        expect(
            parsePackageTokens(['com.observe, java.util', ' com.observe , org.apache ']),
        ).toEqual(['com.observe', 'java.util', 'org.apache']);
    });

    it('preserves order across multiple URL parameter entries', () => {
        expect(
            parsePackageTokens(['pkg.first', 'pkg.second', 'pkg.first', 'pkg.third']),
        ).toEqual(['pkg.first', 'pkg.second', 'pkg.third']);
    });
});

describe('useMethodsFilterParams', () => {
    it('parses tokens and query from search string', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe%2Cjava.util&search=run',
                setSearchParams,
            }),
        );

        expect(result.current.tokens).toEqual(['com.observe', 'java.util']);
        expect(result.current.query).toBe('run');
    });

    it('deduplicates tokens and trims whitespace from URL search params', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=+com.observe+%2C+com.observe+%2C+java.util+',
                setSearchParams,
            }),
        );

        expect(result.current.tokens).toEqual(['com.observe', 'java.util']);
    });

    it('handles multiple duplicate packageFilter URL parameters without duplicate tokens', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe&packageFilter=java.util&packageFilter=com.observe',
                setSearchParams,
            }),
        );

        expect(result.current.tokens).toEqual(['com.observe', 'java.util']);
    });

    it('sets query parameter', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.setQuery('testMethod');
        });

        expect(setSearchParams).toHaveBeenCalledTimes(1);
        const params: URLSearchParams = setSearchParams.mock.calls[0][0];
        expect(params.get('search')).toBe('testMethod');
        expect(params.get('packageFilter')).toBe('com.observe');
    });

    it('deletes query parameter when word is empty', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe&search=oldQuery',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.setQuery('');
        });

        expect(setSearchParams).toHaveBeenCalledTimes(1);
        const params: URLSearchParams = setSearchParams.mock.calls[0][0];
        expect(params.has('search')).toBe(false);
        expect(params.get('packageFilter')).toBe('com.observe');
    });

    it('adds a token, trims it, removes search param, and deduplicates', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe&search=foo',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.addToken('  java.util  ');
        });

        expect(setSearchParams).toHaveBeenCalledTimes(1);
        const params: URLSearchParams = setSearchParams.mock.calls[0][0];
        expect(params.get('packageFilter')).toBe('com.observe,java.util');
        expect(params.has('search')).toBe(false);
    });

    it('ignores adding an existing token or empty token', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.addToken('com.observe');
            result.current.addToken('   ');
        });

        expect(setSearchParams).not.toHaveBeenCalled();
    });

    it('removes a token from the packageFilter parameter', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe%2Cjava.util',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.removeToken('com.observe');
        });

        expect(setSearchParams).toHaveBeenCalledTimes(1);
        const params: URLSearchParams = setSearchParams.mock.calls[0][0];
        expect(params.get('packageFilter')).toBe('java.util');
    });

    it('removes packageFilter entirely when last token is removed', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.removeToken('com.observe');
        });

        expect(setSearchParams).toHaveBeenCalledTimes(1);
        const params: URLSearchParams = setSearchParams.mock.calls[0][0];
        expect(params.has('packageFilter')).toBe(false);
    });

    it('clears all filter and search parameters', () => {
        const setSearchParams = vi.fn();
        const {result} = renderHook(() =>
            useMethodsFilterParams({
                search: '?packageFilter=com.observe&search=foo&other=stay',
                setSearchParams,
            }),
        );

        act(() => {
            result.current.clearAll();
        });

        expect(setSearchParams).toHaveBeenCalledTimes(1);
        const params: URLSearchParams = setSearchParams.mock.calls[0][0];
        expect(params.has('packageFilter')).toBe(false);
        expect(params.has('search')).toBe(false);
        expect(params.get('other')).toBe('stay');
    });
});
