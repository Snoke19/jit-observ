import {describe, expect, it} from 'vitest';
import type {CompiledMethod, CompiledMethodsReport} from '@/lib/api/types.ts';
import {
    compilerOf,
    deriveMethodSummaries,
    methodKey,
    summarizeMethod,
} from '@/features/workbench/methods/method-summary.ts';
import {seedEntry, seedMethod} from './seeds.ts';

function seedReport(methods: CompiledMethod[]): CompiledMethodsReport {
    return {
        modelClassCount: 1,
        rootPackageCount: 1,
        memberCount: 1,
        compiledMemberCount: methods.filter((method) => method.emitted).length,
        compilationCount: methods.reduce((sum, method) => sum + method.compilationCount, 0),
        emittedCount: methods.reduce((sum, method) => sum + method.emittedCount, 0),
        unfinishedCount: 0,
        failedCount: 0,
        c1Count: 0,
        c2Count: 0,
        c2nCount: 0,
        osrCount: 0,
        nativeBytesKnown: 0,
        unknownNativeSizeCount: 0,
        nmethodTagsInLog: 0,
        droppedCompilations: 0,
        codeCacheCompilationEvents: 0,
        lifecycleSummary: '',
        methods,
        warnings: [],
        summary: '',
    };
}

describe('compilerOf', () => {
    it('classifies c2n by kind even without a compiler attribute', () => {
        expect(compilerOf(seedEntry({compiler: null, c2n: true}))).toBe('c2n');
    });

    it('passes c1/c2 through and maps missing compilers to unknown', () => {
        expect(compilerOf(seedEntry({compiler: 'c1'}))).toBe('c1');
        expect(compilerOf(seedEntry({compiler: 'c2'}))).toBe('c2');
        expect(compilerOf(seedEntry({compiler: null, c2n: false}))).toBe('unknown');
    });
});

describe('summarizeMethod', () => {
    it('uses the compiler of the latest compilation as the last compilation state', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({compiler: 'c2', queuedSeconds: 1}),
            seedEntry({compiler: 'c1', queuedSeconds: 5}),
        ]))!;

        expect(summary.lastCompiler).toBe('c1');
    });

    it('ignores c2n stubs when picking the last compilation', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({compiler: 'c1', queuedSeconds: 2}),
            // Stubs arrive later and carry a compiler tag, but are not compilations.
            seedEntry({compiler: 'c1', compileKind: 'c2n', c2n: true, queuedSeconds: 9}),
        ]))!;

        expect(summary.lastCompiler).toBe('c1');
    });

    it('falls back to a stub when the method was never compiled', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({compiler: 'c1', compileKind: 'c2n', c2n: true}),
        ]))!;

        expect(summary.lastCompiler).toBe('c2n');
    });

    it('aggregates compilations, compiler counts, deopts and executions', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({
                compiler: 'c1',
                iicount: 100,
                lifecycle: {...seedEntry().lifecycle, deoptReasons: ['constraint', 'unstable'], empty: false},
            }),
            seedEntry({compiler: 'c2', iicount: 500}),
            seedEntry({compiler: 'c1', iicount: null}),
        ]))!;

        expect(summary.compilations).toBe(3);
        expect(summary.c1Count).toBe(2);
        expect(summary.c2Count).toBe(1);
        // One entry per recorded deoptimization event, summed over all attempts.
        expect(summary.deoptCount).toBe(2);
        // Executions use the invocation count (iicount) of the latest attempt
        // that recorded one — not the attempt count.
        expect(summary.executions).toBe(500);
    });

    it('does not count c2n stubs as C1/C2 compilations', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({compiler: 'c1'}),
            seedEntry({compiler: 'c1', compileKind: 'c2n', c2n: true}),
        ]))!;

        expect(summary.compilations).toBe(2);
        expect(summary.c1Count).toBe(1);
        expect(summary.c2Count).toBe(0);
    });

    it('leaves executions unavailable when no attempt recorded an invocation count', () => {
        const summary = summarizeMethod(seedMethod([seedEntry({iicount: null})]))!;
        expect(summary.executions).toBeNull();
    });

    it('takes executions from the newest attempt even when records are out of order', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({iicount: 500, queuedSeconds: 5}),
            seedEntry({iicount: 100, queuedSeconds: 1}),
        ]))!;

        expect(summary.executions).toBe(500);
    });

    it('flags OSR when any attempt was an on-stack replacement', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({osr: true, compileKind: 'osr', osrBci: 6}),
            seedEntry(),
        ]))!;
        expect(summary.hasOsr).toBe(true);
    });

    it('returns null for methods without compilations', () => {
        expect(summarizeMethod(seedMethod([]))).toBeNull();
    });
});

describe('deriveMethodSummaries', () => {
    it('skips methods without compilations and keeps backend order', () => {
        const report = seedReport([
            seedMethod([seedEntry()], {memberSignature: 'a.A.m', memberName: 'm'}),
            seedMethod([]),
            seedMethod([seedEntry()], {memberSignature: 'b.B.n', memberName: 'n'}),
        ]);

        const summaries = deriveMethodSummaries(report);
        expect(summaries.map((summary) => summary.method.memberSignature)).toEqual(['a.A.m', 'b.B.n']);
    });
});

describe('methodKey', () => {
    it('distinguishes overloads that share a member signature', () => {
        const a = seedMethod([seedEntry()], {paramTypeNames: ['int']});
        const b = seedMethod([seedEntry()], {paramTypeNames: ['int', 'long']});
        expect(methodKey(a)).not.toBe(methodKey(b));
    });
});
