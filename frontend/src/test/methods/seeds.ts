import type {CompiledMethod, CompiledMethodsReport} from '@/lib/api/types.ts';

let nextCompileId = 1;

export function seedMethod(overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    const compileId = String(nextCompileId++);
    return {
        compileId: compileId,
        methodName: 'run',
        signature: 'com.demo.Test',
        lastCompiler: 'C2',
        lastCompilationKind: 'NORMAL',
        lastLevel: 'LEVEL_4',
        iicount: 1000,
        nativeSize: 1024,
        totalCompiles: 1,
        compilerCounts: {C2: 1},
        queuedSeconds: 1.0,
        compileStartSeconds: 1.5,
        methodEmitSeconds: 2.0,
        ...overrides,
    };
}

export function seedReport(
    methods: CompiledMethod[] = [],
    overrides: Partial<CompiledMethodsReport> = {},
): CompiledMethodsReport {
    return {
        compiledMemberCount: methods.length,
        compilationCount: methods.reduce((sum, m) => sum + m.totalCompiles, 0),
        emittedCount: methods.reduce((sum, m) => sum + m.totalCompiles, 0),
        failedCount: 0,
        c1Count: methods.reduce((sum, m) => sum + (m.compilerCounts.C1 ?? 0), 0),
        c2Count: methods.reduce((sum, m) => sum + (m.compilerCounts.C2 ?? 0), 0),
        c2nCount: 0,
        osrCount: methods.filter((m) => m.lastCompilationKind === 'OSR').length,
        unfinishedCount: 0,
        nativeBytesKnown: methods.reduce((sum, m) => sum + (m.nativeSize ?? 0), 0),
        unknownNativeSizeCount: methods.filter((m) => m.nativeSize === null).length,
        methods,
        ...overrides,
    };
}
