import {describe, expect, it} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {outcome} from '@/features/workbench/methods/details/compilationOutcome.ts';

const entry: CompilationTimelineEntry = {
    compileId: '1',
    failureReason: null,
    failed: false,
    stale: false,
    emitted: false,
    compiler: null,
    compilationKind: null,
    level: null,
    queuedSeconds: null,
    compileStartSeconds: null,
    methodEmitSeconds: null,
    iicount: null,
    nativeSize: null,
};

describe('compilation outcome', () => {
    it('classifies emission independently of timestamp availability', () => {
        expect(outcome({...entry, emitted: true})).toBe('Installed');
        expect(outcome({...entry, emitted: false})).toBe('Unknown');
    });

    it('keeps failure ahead of emission while stale remains a separate flag', () => {
        expect(outcome({...entry, failed: true, stale: true, emitted: true})).toBe('Failed');
    });
});
