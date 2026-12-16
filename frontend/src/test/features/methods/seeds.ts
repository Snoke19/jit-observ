import type {CompiledMethod, CompiledMethodsReport} from '@/lib/api/types.ts';

let nextCompileId = 1;

function countByCompiler(method: CompiledMethod, compiler: string): number {
    return method.compilerCounts.filter((entry) => entry.compiler === compiler).length;
}

export function seedMethod(overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    const compileId = String(nextCompileId++);
    return {
        methodId: compileId,
        compileId: compileId,
        methodName: 'run',
        signature: 'com.demo.Test',
        returnTypeName: 'void',
        paramTypeNames: [],
        lastCompiler: 'C2',
        lastCompilationKind: null,
        lastLevel: 'LEVEL_4',
        iicount: 1000,
        nativeSize: 1024,
        totalCompiles: 1,
        compilerCounts: [{compiler: 'C2', compilationKind: null}],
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
        staleCount: 0,
        compilersCount: {
            C1: methods.reduce((sum, m) => sum + countByCompiler(m, 'C1'), 0),
            C2: methods.reduce((sum, m) => sum + countByCompiler(m, 'C2'), 0)
        },
        compilationKindsCount: {OSR: methods.filter((m) => m.lastCompilationKind === 'OSR').length},
        levelsCount: {},
        nativeBytesKnown: methods.reduce((sum, m) => sum + (m.nativeSize ?? 0), 0),
        methods,
        ...overrides,
    };
}
