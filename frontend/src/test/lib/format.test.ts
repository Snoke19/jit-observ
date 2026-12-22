import {describe, expect, it} from 'vitest';
import {formatBytes, formatDeclaration, formatLocalTimestamp, formatMillis, formatSeconds} from '@/lib/format.ts';

// vite.config.ts pins TZ to America/New_York, so these expectations are local time.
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

describe('formatSeconds', () => {
    it('formats log seconds with millisecond precision and marks missing values', () => {
        expect(formatSeconds(1.9854)).toBe('1.985 s');
        expect(formatSeconds(null)).toBe('N/A');
    });

    it('gradates to larger units as the value grows', () => {
        expect(formatSeconds(59.999)).toBe('59.999 s');
        expect(formatSeconds(90)).toBe('1.5 min');
        expect(formatSeconds(7200)).toBe('2 h');
        expect(formatSeconds(90000)).toBe('1.04 d');
        expect(formatSeconds(1209600)).toBe('2 w');
        expect(formatSeconds(6574365)).toBe('2.5 mo');
        expect(formatSeconds(63113904)).toBe('2 y');
    });
});

describe('formatMillis', () => {
    it('formats integer milliseconds with thousands separator and ms suffix', () => {
        expect(formatMillis(12)).toBe('12 ms');
        expect(formatMillis(1250)).toBe('1,250 ms');
        expect(formatMillis(12500)).toBe('12,500 ms');
    });

    it('preserves fractional millisecond precision', () => {
        expect(formatMillis(1250.5)).toBe('1,250.5 ms');
        expect(formatMillis(0.125)).toBe('0.125 ms');
    });

    it('marks null values as N/A', () => {
        expect(formatMillis(null)).toBe('N/A');
    });
});

// The shared declaration formatter behind MethodSummary and the timeline
// tooltip title. MethodSummary renders the declaring class on its own line,
// so qualification stays opt-in; the tooltip opts in.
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
        // Timeline refs carry no constructor flag and no modifiers.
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
