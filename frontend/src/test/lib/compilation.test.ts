import {describe, expect, it} from 'vitest';
import {compilationKindOf, compilerOf, levelOf} from '@/lib/compilation.ts';
import {nmethod, queued, task, timelineEntry} from '@/test/features/methods/details/view/timeline/timelineEntry.ts';

describe('timeline classification', () => {
    it('prefers the task compiler and falls back to nmethod', () => {
        expect(compilerOf(timelineEntry({
            task: {...task(null), compiler: 'C1'},
            nmethod: {...nmethod(null), compiler: 'C2'},
        }))).toBe('C1');

        expect(compilerOf(timelineEntry({
            nmethod: {...nmethod(null), compiler: 'C2'},
        }))).toBe('C2');

        expect(compilerOf(timelineEntry())).toBeNull();
    });

    it('prefers a recognized task kind over nmethod and falls back from UNKNOWN', () => {
        expect(compilationKindOf(timelineEntry({
            task: {...task(null), compilationKind: 'OSR'},
            nmethod: {...nmethod(null), compilationKind: 'C2N'},
        }))).toBe('OSR');

        expect(compilationKindOf(timelineEntry({
            task: {...task(null), compilationKind: 'UNKNOWN'},
            nmethod: {...nmethod(null), compilationKind: 'C2N'},
        }))).toBe('C2N');

        expect(compilationKindOf(timelineEntry({
            task: {...task(null), compilationKind: 'UNKNOWN'},
        }))).toBe('UNKNOWN');

        expect(compilationKindOf(timelineEntry())).toBeNull();
    });

    it('resolves the level from nmethod, task, queued, then infers C2 level 4', () => {
        expect(levelOf(timelineEntry({
            queued: {...queued(null), level: 'LEVEL_1'},
            task: {...task(null), level: 'LEVEL_2'},
            nmethod: {...nmethod(null), level: 'LEVEL_3'},
        }))).toBe('LEVEL_3');

        expect(levelOf(timelineEntry({
            queued: {...queued(null), level: 'LEVEL_1'},
            task: {...task(null), level: 'LEVEL_2'},
        }))).toBe('LEVEL_2');

        expect(levelOf(timelineEntry({
            queued: {...queued(null), level: 'LEVEL_1'},
        }))).toBe('LEVEL_1');

        expect(levelOf(timelineEntry({
            nmethod: {...nmethod(null), compiler: 'C2'},
        }))).toBe('LEVEL_4');

        expect(levelOf(timelineEntry())).toBeNull();
    });
});
