import {describe, expect, it} from 'vitest';
import type {CompilationEntry, CompiledMethod, CompiledMethodsReport} from '@/lib/api';
import {
    availableLevels,
    compilerOf,
    deriveMethodSummaries,
    methodKey,
    summarizeMethod,
} from '@/features/methods/method-summary.ts';

let nextCompileId = 1;

/** Minimal compilation entry with backend-computed convenience fields. */
function seedEntry(overrides: Partial<CompilationEntry> = {}): CompilationEntry {
    const compileId = String(nextCompileId++);
    const base: CompilationEntry = {
        compileId,
        compiler: 'c2',
        compileKind: 'normal',
        level: 4,
        osrBci: null,
        nativeSize: 1024,
        codeSize: 2048,
        bytecodeSize: 100,
        queuedSeconds: 1,
        startSeconds: 1.5,
        emitSeconds: 2,
        durationSeconds: 0.5,
        emitted: true,
        finished: true,
        success: true,
        hotCount: null,
        count: null,
        backedgeCount: null,
        iicount: null,
        compilerThread: null,
        inline: {
            inlined: 0,
            failed: 0,
            calls: 0,
            maxParseDepth: 0,
            firstFailureReason: null,
            decisions: 0,
            display: '0/0',
            empty: true
        },
        lifecycle: {
            invalidationCount: 0,
            invalidatedSeconds: null,
            deoptReasons: [],
            trapReasons: [],
            lastTrapSeconds: null,
            untimedDeoptCount: 0,
            invalidatedAtLine: null,
            empty: true
        },
        failed: false,
        osr: false,
        c2n: false,
        unfinished: false,
        ...overrides,
    };
    return base;
}

function seedMethod(compilations: CompilationEntry[], overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    const emittedCount = compilations.filter((entry) => entry.emitted).length;
    const emitSeconds = compilations.map((entry) => entry.emitSeconds).filter((value): value is number => value !== null);
    return {
        memberSignature: 'com.demo.Test.run',
        classSignature: 'com.demo.Test',
        memberName: 'run',
        returnTypeName: 'int',
        paramTypeNames: ['long'],
        constructor: false,
        compiled: emittedCount > 0,
        hasClassBytecode: true,
        missingClassDefinition: false,
        compilations,
        compilationCount: compilations.length,
        emittedCount,
        unknownNativeSizeCount: compilations.filter((entry) => entry.nativeSize === null).length,
        nativeBytesKnown: compilations.reduce((sum, entry) => sum + (entry.nativeSize ?? 0), 0),
        firstEmitSeconds: emitSeconds.length > 0 ? Math.min(...emitSeconds) : null,
        lastEmitSeconds: emitSeconds.length > 0 ? Math.max(...emitSeconds) : null,
        emitted: emittedCount > 0,
        ...overrides,
    };
}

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
    it('derives the summary from the latest emission, not the latest attempt', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({compileId: '1', emitSeconds: 2, level: 4, nativeSize: 4096}),
            seedEntry({compileId: '2', emitSeconds: 5, level: 3, nativeSize: 2048}),
        ]))!;

        expect(summary.latestEmission?.compileId).toBe('2');
        expect(summary.level).toBe(3);
        expect(summary.nativeSize).toBe(2048);
        expect(summary.lastEmitSeconds).toBe(5);
    });

    it('falls back to the latest attempt when nothing was emitted', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({
                compileId: '1',
                emitted: false,
                emitSeconds: null,
                success: false,
                failed: true,
                nativeSize: null,
                queuedSeconds: 3
            }),
        ]))!;

        expect(summary.latestEmission).toBeNull();
        expect(summary.nativeSize).toBeNull();
        expect(summary.lastEmitSeconds).toBeNull();
        expect(summary.status).toBe('failed');
        expect(summary.level).toBe(4);
    });

    it('prefers failed status for methods with no emission', () => {
        const failedOnly = summarizeMethod(seedMethod([
            seedEntry({emitted: false, emitSeconds: null, success: false, failed: true, nativeSize: null}),
        ]))!;
        expect(failedOnly.status).toBe('failed');

        const unfinishedOnly = summarizeMethod(seedMethod([
            seedEntry({
                emitted: false,
                finished: false,
                emitSeconds: null,
                success: null,
                failed: false,
                unfinished: true,
                nativeSize: null
            }),
        ]))!;
        expect(unfinishedOnly.status).toBe('unfinished');

        const neither = summarizeMethod(seedMethod([
            seedEntry({
                emitted: false,
                finished: true,
                success: null,
                failed: false,
                nativeSize: null,
                emitSeconds: null
            }),
        ]))!;
        expect(neither.status).toBe('not-emitted');
    });

    it('marks invalidated and deoptimized emissions by their lifecycle', () => {
        const invalidated = summarizeMethod(seedMethod([
            seedEntry({
                lifecycle: {
                    ...seedEntry().lifecycle,
                    invalidationCount: 1,
                    invalidatedSeconds: 9,
                    empty: false
                }
            }),
        ]))!;
        expect(invalidated.status).toBe('invalidated');

        const deoptimized = summarizeMethod(seedMethod([
            seedEntry({lifecycle: {...seedEntry().lifecycle, deoptReasons: ['constraint'], empty: false}}),
        ]))!;
        expect(deoptimized.status).toBe('deoptimized');

        const clean = summarizeMethod(seedMethod([seedEntry()]))!;
        expect(clean.status).toBe('emitted');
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

    it('picks the latest emission by emitSeconds even when records are out of order', () => {
        const summary = summarizeMethod(seedMethod([
            seedEntry({compileId: '9', emitSeconds: 7}),
            seedEntry({compileId: '4', emitSeconds: 3}),
        ]))!;
        expect(summary.latestEmission?.compileId).toBe('9');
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

describe('availableLevels', () => {
    it('collects distinct levels ascending and drops unknowns', () => {
        const summaries = [
            summarizeMethod(seedMethod([seedEntry({level: 3})]))!,
            summarizeMethod(seedMethod([seedEntry({level: null})]))!,
            summarizeMethod(seedMethod([seedEntry({level: 1})]))!,
        ];
        expect(availableLevels(summaries)).toEqual([1, 3]);
    });
});

describe('methodKey', () => {
    it('distinguishes overloads that share a member signature', () => {
        const a = seedMethod([seedEntry()], {paramTypeNames: ['int']});
        const b = seedMethod([seedEntry()], {paramTypeNames: ['int', 'long']});
        expect(methodKey(a)).not.toBe(methodKey(b));
    });
});
