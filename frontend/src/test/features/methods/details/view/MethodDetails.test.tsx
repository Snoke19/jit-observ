import {cleanup, fireEvent, render, screen, within} from '@testing-library/react';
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

function staleAttempt(): CompilationTimelineEntry {
    return {
        compileId: '5',
        failureReason: 'stale task',
        taskFailed: true,
        stale: true,
        emitted: false,
        queued: {
            attributes: {iicount: '1200'},
            stampSeconds: 5,
            level: 'LEVEL_3',
        },
        task: {
            attributes: {bytes: '128'},
            stampSeconds: 6,
            compiler: 'C1',
            level: null,
            compilationKind: null,
        },
        taskDone: null,
        nmethod: null,
    };
}

function emittedAttempt(): CompilationTimelineEntry {
    return {
        compileId: '42',
        failureReason: null,
        taskFailed: false,
        stale: false,
        emitted: true,
        queued: {
            attributes: {count: '500', backedge_count: '10', iicount: '15000'},
            stampSeconds: 0.1,
            level: 'LEVEL_3',
        },
        task: {
            attributes: {count: '3500', backedge_count: '20', iicount: '15500'},
            stampSeconds: 0.105,
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
        },
        taskDone: {
            attributes: {count: '4000', backedge_count: '25', nmsize: '256'},
        },
        nmethod: {
            attributes: {address: '0x1000', entry: '0x1040'},
            stampSeconds: 0.11,
            compiler: 'C2',
            level: 'LEVEL_4',
            compilationKind: 'OSR',
        },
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

    it('shows the bytecode section when at least one metric is available', () => {
        render(<MethodDetails method={{...methodWithAttempts([]), bytecodeSizeBytes: 21}}/>);

        expect(screen.getByText('Bytecode Statistics')).not.toBeNull();
        expect(screen.getByText('21 B')).not.toBeNull();
    });

    it('groups metrics by lifecycle stage and displays stage-specific counters separately', () => {
        render(<MethodDetails method={methodWithAttempts([emittedAttempt()])}/>);

        const queuedGroup = screen.getByRole('region', {name: 'Queued'});
        expect(within(queuedGroup).getByText('500')).not.toBeNull();
        expect(within(queuedGroup).getByText('10')).not.toBeNull();
        expect(within(queuedGroup).getByText('15000')).not.toBeNull();

        const taskGroup = screen.getByRole('region', {name: 'Task'});
        expect(within(taskGroup).getByText('3500')).not.toBeNull();
        expect(within(taskGroup).getByText('20')).not.toBeNull();
        expect(within(taskGroup).getByText('15500')).not.toBeNull();

        const taskDoneGroup = screen.getByRole('region', {name: 'Task Done'});
        expect(within(taskDoneGroup).getByText('4000')).not.toBeNull();
        expect(within(taskDoneGroup).getByText('25')).not.toBeNull();
        expect(within(taskDoneGroup).getByText('256')).not.toBeNull();

        const nmethodGroup = screen.getByRole('region', {name: 'Nmethod'});
        expect(within(nmethodGroup).getByText('0x1000')).not.toBeNull();
        expect(within(nmethodGroup).getByText('0x1040')).not.toBeNull();
    });

    it('omits empty stage groups and updates details when selecting another attempt', () => {
        render(<MethodDetails method={methodWithAttempts([staleAttempt(), emittedAttempt()])}/>);

        expect(screen.getAllByText('#5').length).toBeGreaterThan(0);
        expect(screen.getByRole('region', {name: 'Queued'})).not.toBeNull();
        expect(screen.getByRole('region', {name: 'Task'})).not.toBeNull();
        expect(screen.queryByRole('region', {name: 'Task Done'})).toBeNull();
        expect(screen.queryByRole('region', {name: 'Nmethod'})).toBeNull();

        const secondAttemptRow = screen.getByText('#42').closest('[role="listitem"]');
        expect(secondAttemptRow).not.toBeNull();
        fireEvent.click(secondAttemptRow!);

        expect(screen.getByRole('region', {name: 'Task Done'})).not.toBeNull();
        expect(screen.getByRole('region', {name: 'Nmethod'})).not.toBeNull();
        expect(within(screen.getByRole('region', {name: 'Task Done'})).getByText('4000')).not.toBeNull();
    });
});
