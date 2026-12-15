import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import type {CompilationTimelineEntry, CompiledMethodInfo} from '@/lib/api/types.ts';
import {MethodDetails} from "@/features/workbench/methods/details/view/MethodDetails.tsx";

afterEach(cleanup);

function methodWithAttempts(compilationTimelineEntries: CompilationTimelineEntry[]): CompiledMethodInfo {
    return {
        methodId: 'method-id',
        methodName: 'run',
        signature: null,
        returnTypeName: null,
        paramTypeNames: null,
        modifiers: null,
        constructor: false,
        bytecodeSizeBytes: null,
        bytecodeInstructionCount: null,
        exceptionHandlerCount: null,
        lineTableEntryCount: null,
        firstSourceLine: null,
        lastSourceLine: null,
        compilationTimelineEntries,
    };
}

describe('MethodDetails', () => {
    it('shows the selection prompt when there are no compilation events', () => {
        const method = methodWithAttempts([]);

        render(<MethodDetails method={method}/>);

        expect(screen.getByText('Select a compilation event in the timeline to inspect its details.'))
            .not.toBeNull();
    });

    it('hides the bytecode section when no bytecode metric is available', () => {
        render(<MethodDetails method={methodWithAttempts([])}/>);

        expect(screen.queryByText('Bytecode Statistics')).toBeNull();
    });

    it('shows the declaration with modifiers, return type and parameters', () => {
        const method = {
            ...methodWithAttempts([]),
            methodName: 'compute',
            modifiers: 'public static',
            constructor: false,
            returnTypeName: 'int',
            paramTypeNames: ['int', 'String'],
        };

        render(<MethodDetails method={method}/>);

        expect(screen.getByText('public static int compute(int, String)')).not.toBeNull();
    });

    it('omits the invented parameter list when the parameters are unknown', () => {
        const method = {
            ...methodWithAttempts([]),
            methodName: 'compute',
            returnTypeName: 'int',
            paramTypeNames: null,
        };

        render(<MethodDetails method={method}/>);

        expect(screen.getByText('int compute')).not.toBeNull();
        expect(screen.queryByText('int compute()')).toBeNull();
    });

    it('shows no return type for constructors', () => {
        const method = {
            ...methodWithAttempts([]),
            methodName: '<init>',
            modifiers: 'public',
            constructor: true,
            returnTypeName: 'void',
            paramTypeNames: ['int'],
        };

        render(<MethodDetails method={method}/>);

        expect(screen.getByText('public <init>(int)')).not.toBeNull();
    });

    it('shows the bytecode section when at least one metric is available', () => {
        render(<MethodDetails method={{...methodWithAttempts([]), bytecodeSizeBytes: 21}}/>);

        expect(screen.getByText('Bytecode Statistics')).not.toBeNull();
        expect(screen.getByText('21 B')).not.toBeNull();
    });
});
