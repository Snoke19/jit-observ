import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import type {CompiledMethodInfo} from '@/lib/api/types.ts';
import {MethodDetails} from "@/features/workbench/methods/details/view/MethodDetails.tsx";

afterEach(cleanup);

function methodWithOneStaleAttempt(): CompiledMethodInfo {
    return {
        id: 'method-id',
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
        compilationTimelineEntries: [{
            compileId: '5',
            failureReason: 'stale task',
            failed: true,
            stale: true,
            emitted: false,
            compiler: 'STALE_TASK',
            compilationKind: null,
            level: null,
            queuedSeconds: 5,
            compileStartSeconds: 6,
            methodEmitSeconds: null,
            iicount: null,
            nativeSize: null,
            osrBci: null,
            bytes: null,
            count: null,
            backEdgeCount: null,
            blocking: null,
        }],
    };
}

describe('MethodDetails', () => {
    it('shows the selection prompt when there are no compilation events', () => {
        const method = methodWithOneStaleAttempt();
        method.compilationTimelineEntries = [];

        render(<MethodDetails method={method}/>);

        expect(screen.getByText('Select a compilation event in the timeline to inspect its details.'))
            .not.toBeNull();
    });
});
