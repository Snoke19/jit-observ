import {describe, expect, it} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import {outcome} from '@/features/workbench/methods/details/model/compilationOutcome.ts';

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
    osrBci: null,
    bytes: null,
    count: null,
    backEdgeCount: null,
    blocking: null,
};

describe('compilation outcome', () => {
    it('classifies emission independently of timestamp availability', () => {
        expect(outcome({...entry, emitted: true})).toBe('Installed');
        expect(outcome({...entry, emitted: false})).toBe('Unknown');
    });

    it('gives stale its specific outcome when it coexists with failure', () => {
        expect(outcome({...entry, failed: true, stale: true})).toBe('Stale');
    });

    it('keeps a non-stale failure ahead of emission', () => {
        expect(outcome({...entry, failed: true, emitted: true})).toBe('Failed');
    });
});
