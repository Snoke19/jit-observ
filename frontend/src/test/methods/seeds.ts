import type {CompilationEntry, CompiledMethod} from '@/lib/api/types.ts';

let nextCompileId = 1;

/** Minimal compilation entry with backend-computed convenience fields. */
export function seedEntry(overrides: Partial<CompilationEntry> = {}): CompilationEntry {
    const compileId = String(nextCompileId++);
    return {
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
}

export function seedMethod(compilations: CompilationEntry[], overrides: Omit<Partial<CompiledMethod>, 'constructor'> = {}): CompiledMethod {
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
