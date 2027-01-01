import type {CompiledMethod, CompiledMethodsReport} from '@/lib/api/types.ts';

let nextCompileId = 1;

export function seedMethod(overrides: Partial<CompiledMethod> = {}): CompiledMethod {
    const compileId = String(nextCompileId++);
    return {
        methodId: compileId,
        compileId: compileId,
        methodName: 'run',
        signature: 'com.demo.Test',
        returnTypeName: 'void',
        paramTypeNames: [],
        stale: false,
        lastCompiler: 'C2',
        lastCompilationKind: null,
        lastLevel: 'LEVEL_4',
        iicount: 1000,
        nativeSize: 1024,
        totalCompiles: 1,
        compilerCounts: [{compiler: 'C2', compilationKind: null}],
        queuedMillis: 1000,
        compileStartMillis: 1500,
        methodEmitMillis: 2000,
        ...overrides,
    };
}

export function seedReport(methods: CompiledMethod[] = []): CompiledMethodsReport {
    return {methods};
}
