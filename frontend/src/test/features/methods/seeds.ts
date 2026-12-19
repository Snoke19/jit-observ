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

export function seedReport(methods: CompiledMethod[] = []): CompiledMethodsReport {
    return {methods};
}
