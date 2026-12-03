import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {MethodDetails} from '@/features/workbench/methods/details/view/MethodDetails.tsx';
import type {CompiledMethodInfo} from '@/lib/api/types.ts';

afterEach(cleanup);

describe('MethodDetails', () => {
    it('shows stale instead of generic failure in the attempts table and timeline list', () => {
        const method: CompiledMethodInfo = {
            id: 'method-id',
            methodName: 'run',
            signature: null,
            returnTypeName: null,
            paramTypeNames: null,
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
            }],
        };
        const {container} = render(<MethodDetails method={method}/>);

        expect(screen.getAllByText('Stale')).toHaveLength(2);
        const cells = container.querySelectorAll('tbody tr td');
        expect(cells[9].textContent).toBe('Stale');
        expect(cells[10].textContent).toBe('Yes');
        expect(cells[11].textContent).toBe('stale task');
    });
});
