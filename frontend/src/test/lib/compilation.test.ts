import {describe, expect, it} from 'vitest';
import {getCompilationKind, getCompilationLevel, getCompiler} from '@/lib/compilation-metadata.ts';
import {nmethod, queued, task, timelineEntry} from '@/test/features/methods/details/view/timeline/timelineEntry.ts';

describe('timeline classification', () => {
    it('prefers the task compiler and falls back to nmethod', () => {
        expect(getCompiler(timelineEntry({
            task: {...task(null), compiler: 'C1'},
            nmethod: {...nmethod(null), compiler: 'C2'},
        }))).toBe('C1');

        expect(getCompiler(timelineEntry({
            nmethod: {...nmethod(null), compiler: 'C2'},
        }))).toBe('C2');

        expect(getCompiler(timelineEntry())).toBeNull();
    });

    it('prefers a recognized task kind over nmethod and falls back from UNKNOWN', () => {
        expect(getCompilationKind(timelineEntry({
            task: {...task(null), compilationKind: 'OSR'},
            nmethod: {...nmethod(null), compilationKind: 'C2N'},
        }))).toBe('OSR');

        expect(getCompilationKind(timelineEntry({
            task: {...task(null), compilationKind: 'UNKNOWN'},
            nmethod: {...nmethod(null), compilationKind: 'C2N'},
        }))).toBe('C2N');

        expect(getCompilationKind(timelineEntry({
            task: {...task(null), compilationKind: 'UNKNOWN'},
        }))).toBe('UNKNOWN');

        expect(getCompilationKind(timelineEntry())).toBeNull();
    });

    it('resolves the level from nmethod, task, queued, then infers C2 level 4', () => {
        expect(getCompilationLevel(timelineEntry({
            queued: {...queued(null), level: 'LEVEL_1'},
            task: {...task(null), level: 'LEVEL_2'},
            nmethod: {...nmethod(null), level: 'LEVEL_3'},
        }))).toBe('LEVEL_3');

        expect(getCompilationLevel(timelineEntry({
            queued: {...queued(null), level: 'LEVEL_1'},
            task: {...task(null), level: 'LEVEL_2'},
        }))).toBe('LEVEL_2');

        expect(getCompilationLevel(timelineEntry({
            queued: {...queued(null), level: 'LEVEL_1'},
        }))).toBe('LEVEL_1');

        expect(getCompilationLevel(timelineEntry({
            nmethod: {...nmethod(null), compiler: 'C2'},
        }))).toBe('LEVEL_4');

        expect(getCompilationLevel(timelineEntry())).toBeNull();
    });
});
