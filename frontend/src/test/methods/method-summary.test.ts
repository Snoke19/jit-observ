import {describe, expect, it} from 'vitest';
import {
    deriveMethodSummaries,
    formatLevel,
    methodKey,
    summarizeMethod,
} from '@/features/workbench/methods/method-summary.ts';
import {seedMethod, seedReport} from './seeds.ts';

describe('formatLevel', () => {
    it('formats LEVEL_X to LX and null to dash', () => {
        expect(formatLevel('LEVEL_0')).toBe('L0');
        expect(formatLevel('LEVEL_4')).toBe('L4');
        expect(formatLevel(null)).toBe('—');
    });
});

describe('summarizeMethod', () => {
    it('extracts compiler, level, totalCompiles, compiler counts, and executions', () => {
        const method = seedMethod({
            lastCompiler: 'C1',
            lastLevel: 'LEVEL_3',
            totalCompiles: 3,
            compilerCounts: {C1: 2, C2: 1},
            iicount: 500,
            lastCompilationKind: 'NORMAL',
        });

        const summary = summarizeMethod(method);

        expect(summary.lastCompiler).toBe('C1');
        expect(summary.lastLevel).toBe('LEVEL_3');
        expect(summary.compilations).toBe(3);
        expect(summary.c1Count).toBe(2);
        expect(summary.c2Count).toBe(1);
        expect(summary.executions).toBe(500);
        expect(summary.hasOsr).toBe(false);
    });

    it('flags OSR when compilation kind is OSR', () => {
        const method = seedMethod({lastCompilationKind: 'OSR'});
        expect(summarizeMethod(method).hasOsr).toBe(true);
    });

    it('leaves executions null when iicount is null', () => {
        const method = seedMethod({iicount: null});
        expect(summarizeMethod(method).executions).toBeNull();
    });
});

describe('deriveMethodSummaries', () => {
    it('maps all methods in report order', () => {
        const report = seedReport([
            seedMethod({methodName: 'm', signature: 'a.A'}),
            seedMethod({methodName: 'n', signature: 'b.B'}),
        ]);

        const summaries = deriveMethodSummaries(report);
        expect(summaries.map((s) => `${s.method.signature}.${s.method.methodName}`)).toEqual(['a.A.m', 'b.B.n']);
    });
});

describe('methodKey', () => {
    it('creates key from signature, methodName and compileId', () => {
        const a = seedMethod({signature: 'com.A', methodName: 'run', lastCompileId: '10'});
        const b = seedMethod({signature: 'com.A', methodName: 'run', lastCompileId: '20'});
        expect(methodKey(a)).toBe('com.A.run#10');
        expect(methodKey(b)).toBe('com.A.run#20');
        expect(methodKey(a)).not.toBe(methodKey(b));
    });
});
