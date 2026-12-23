import {describe, expect, it} from 'vitest';
import {formatBytes, formatDeclaration, formatLocalTimestamp, formatMillis} from '@/lib/format.ts';

describe('formatLocalTimestamp', () => {
    it('converts a UTC timestamp to local time', () => {
        expect(formatLocalTimestamp('2026-10-06T10:00:00Z')).toBe('2026-10-06 06:00',);
    });

    it('converts a UTC timestamp to the previous local calendar day', () => {
        expect(formatLocalTimestamp('2026-01-01T02:30:00Z')).toBe('2025-12-31 21:30',);
    });

    it('zero-pads month, day, hour, and minute', () => {
        expect(formatLocalTimestamp('2026-01-05T14:07:00Z')).toBe('2026-01-05 09:07',);
    });

    it('uses the local standard and daylight-saving offsets', () => {
        expect(formatLocalTimestamp('2026-01-15T12:00:00Z')).toBe('2026-01-15 07:00',);
        expect(formatLocalTimestamp('2026-07-15T12:00:00Z')).toBe('2026-07-15 08:00',);
    });

    it('handles daylight-saving transitions', () => {
        expect(formatLocalTimestamp('2026-03-08T06:59:00Z')).toBe('2026-03-08 01:59',);
        expect(formatLocalTimestamp('2026-03-08T07:00:00Z')).toBe('2026-03-08 03:00',);
        expect(formatLocalTimestamp('2026-11-01T05:59:00Z')).toBe('2026-11-01 01:59',);
        expect(formatLocalTimestamp('2026-11-01T06:00:00Z')).toBe('2026-11-01 01:00',);
    });

    it('converts a timestamp with an explicit timezone offset', () => {
        expect(formatLocalTimestamp('2026-01-01T10:00:00+02:00')).toBe('2026-01-01 03:00',);
        expect(formatLocalTimestamp('2026-01-01T23:30:00-12:00')).toBe('2026-01-02 06:30',);
    });

    it('returns the original input when the timestamp is invalid', () => {
        expect(formatLocalTimestamp('not-a-timestamp')).toBe('not-a-timestamp',);
        expect(formatLocalTimestamp('')).toBe('');
    });

    it('leaves an already-formatted local timestamp unchanged', () => {
        expect(formatLocalTimestamp('2026-10-06 10:00')).toBe('2026-10-06 10:00',);
    });
});

describe('formatBytes', () => {
    it('formats sizes and marks an unknown size with N/A', () => {
        expect(formatBytes(1536)).toBe('1.5 KB');
        expect(formatBytes(null)).toBe('N/A');
    });
});

describe('formatMillis', () => {
    it('formats integer milliseconds with thousands separator and ms suffix', () => {
        expect(formatMillis(12)).toBe('12 ms');
        expect(formatMillis(1250)).toBe('1,250 ms');
        expect(formatMillis(12500)).toBe('12,500 ms');
    });

    it('preserves fractional millisecond precision up to 3 decimal places', () => {
        expect(formatMillis(1250.5)).toBe('1,250.5 ms');
        expect(formatMillis(0.125)).toBe('0.125 ms');
        expect(formatMillis(1.234)).toBe('1.234 ms');
    });

    it('preserves fractional precision beyond 3 decimal places', () => {
        expect(formatMillis(1.2345)).toBe('1.2345 ms');
        expect(formatMillis(0.123456)).toBe('0.123456 ms');
    });

    it('handles zero and negative values', () => {
        expect(formatMillis(0)).toBe('0 ms');
        expect(formatMillis(-5)).toBe('-5 ms');
        expect(formatMillis(-1250.5)).toBe('-1,250.5 ms');
    });

    it('marks null values as N/A', () => {
        expect(formatMillis(null)).toBe('N/A');
    });
});

describe('formatDeclaration', () => {
    it('joins modifiers, return type and parameters', () => {
        expect(formatDeclaration({
            modifiers: 'public static',
            returnTypeName: 'int',
            methodName: 'compute',
            paramTypeNames: ['int', 'String'],
            isConstructor: false,
        })).toBe('public static int compute(int, String)');
    });

    it('omits modifiers and return type when they are absent', () => {
        expect(formatDeclaration({returnTypeName: null, methodName: 'compute', paramTypeNames: ['int']}))
            .toBe('compute(int)');
    });

    it('drops the return type for constructors flagged by the API', () => {
        expect(formatDeclaration({
            modifiers: 'public',
            isConstructor: true,
            returnTypeName: 'void',
            methodName: '<init>',
            paramTypeNames: ['int'],
        })).toBe('public <init>(int)');
    });

    it('drops the return type for <init> members without a constructor flag', () => {
        expect(formatDeclaration({methodName: '<init>', returnTypeName: 'void', paramTypeNames: ['int']}))
            .toBe('<init>(int)');
    });

    it('omits the parentheses when the parameter list is unknown', () => {
        expect(formatDeclaration({returnTypeName: 'int', methodName: 'compute', paramTypeNames: null}))
            .toBe('int compute');
    });

    it('renders empty parentheses for a known-empty parameter list', () => {
        expect(formatDeclaration({returnTypeName: 'int', methodName: 'compute', paramTypeNames: []}))
            .toBe('int compute()');
    });

    it('qualifies with the declaring class only when requested', () => {
        const method = {
            returnTypeName: 'int',
            methodName: 'compute',
            signature: 'com.example.Worker',
            paramTypeNames: ['int'],
        };

        expect(formatDeclaration(method, {qualifyWithSignature: true})).toBe('int com.example.Worker.compute(int)');
        expect(formatDeclaration(method)).toBe('int compute(int)');
    });

    it('falls back to the bare signature for class-only members when qualifying', () => {
        expect(formatDeclaration(
            {methodName: null, signature: 'example.Sample', returnTypeName: null, paramTypeNames: null},
            {qualifyWithSignature: true},
        )).toBe('example.Sample');
    });

    it('keeps the return type ahead of fragment parameters without qualifying them', () => {
        expect(formatDeclaration(
            {methodName: null, signature: 'example.Sample', returnTypeName: 'int', paramTypeNames: ['long']},
            {qualifyWithSignature: true},
        )).toBe('int (long)');
    });
});
