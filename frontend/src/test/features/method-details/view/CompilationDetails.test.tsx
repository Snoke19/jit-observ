import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';
import {CompilationDetails} from '@/features/workbench/method-details/view/CompilationDetails.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

afterEach(cleanup);

function entry(overrides: Partial<CompilationTimelineEntry> = {}): CompilationTimelineEntry {
    return {
        compileId: '1',
        failureReason: null,
        taskFailed: false,
        installed: false,
        queued: null,
        task: null,
        taskDone: null,
        nmethod: null,
        ...overrides,
    };
}

const queued = {attributes: {bytes: '60'}, stampMillis: 100, level: null, additionalTags: []};
const task = {
    attributes: {compiler: 'c2'},
    stampMillis: 110,
    compiler: 'C2' as const,
    level: 'LEVEL_4' as const,
    compilationKind: null,
    uncommonTraps: [],
    additionalTags: [],
};
const nmethod = {
    attributes: {compiler: 'c2'},
    stampMillis: 120,
    compiler: 'C2' as const,
    level: 'LEVEL_4' as const,
    compilationKind: null,
    additionalTags: [],
};
const taskDone = {attributes: {success: '1'}, stampMillis: 130, additionalTags: []};

describe('CompilationDetails', () => {
    it('shows a successful lifecycle with semantic and classification badges', () => {
        render(<CompilationDetails
            compilation={entry({compileId: '7', installed: true, queued, task, nmethod, taskDone})}
        />);

        expect(screen.getByText('#7')).not.toBeNull();
        expect(screen.getByText('C2')).not.toBeNull();
        expect(screen.getByText('L4')).not.toBeNull();
        expect(screen.getByText('Installed')).not.toBeNull();
        expect(screen.getByText('Queued').className).toContain('text-timeline-event-queue');
        expect(screen.getByText('Task').className).toContain('text-foreground');
        expect(screen.getByText('Nmethod').className).toContain('text-timeline-event-nmethod');
        expect(screen.getByText('Task Done').className).toContain('text-success');
    });

    it('shows a failed lifecycle with the failure reason and no nmethod', () => {
        render(<CompilationDetails
            compilation={entry({
                compileId: '8',
                taskFailed: true,
                failureReason: 'Method is too large to compile',
                queued,
                task,
                taskDone: {attributes: {success: '0'}, stampMillis: 130, additionalTags: []},
            })}
        />);

        expect(screen.getByText('Failed')).not.toBeNull();
        expect(screen.getByText('Method is too large to compile')).not.toBeNull();
        expect(screen.getByText('Not installed')).not.toBeNull();
        expect(screen.getByText('Task Done').className).toContain('text-destructive');
    });

    it('shows absent stages for a partially recorded lifecycle', () => {
        render(<CompilationDetails
            compilation={entry({
                compileId: '9',
                queued,
                task: {...task, compiler: 'C1', level: 'LEVEL_3'},
            })}
        />);

        expect(screen.getByText('Unknown')).not.toBeNull();
        expect(screen.getByText('C1')).not.toBeNull();
        expect(screen.getByText('L3')).not.toBeNull();
        expect(screen.getAllByText('Not recorded')).toHaveLength(2);
    });

    it('shows an existing stage event with empty attributes as present', () => {
        render(<CompilationDetails
            compilation={entry({
                compileId: '10',
                queued: {attributes: {}, stampMillis: 100, level: null, additionalTags: []},
            })}
        />);

        expect(screen.getByText('Queued').className).toContain('text-timeline-event-queue');
        expect(screen.getByText('No attributes recorded.')).not.toBeNull();
        expect(screen.getAllByText('Not recorded')).toHaveLength(3);
    });

    it('shows an existing stage event without an attributes object as present', () => {
        render(<CompilationDetails
            compilation={entry({
                compileId: '11',
                queued: {stampMillis: 100, level: null, additionalTags: []},
            })}
        />);

        expect(screen.getByText('Queued').className).toContain('text-timeline-event-queue');
        expect(screen.getByText('No attributes recorded.')).not.toBeNull();
        expect(screen.getAllByText('Not recorded')).toHaveLength(3);
    });

    it('keeps a failed Task Done stage failed when its attributes are empty', () => {
        render(<CompilationDetails
            compilation={entry({
                compileId: '12',
                taskFailed: true,
                queued,
                task,
                taskDone: {attributes: {}, stampMillis: 130, additionalTags: []},
            })}
        />);

        expect(screen.getByText('Task Done').className).toContain('text-destructive');
        expect(screen.getByText('No attributes recorded.')).not.toBeNull();
        expect(screen.getByText('Not installed')).not.toBeNull();
    });

    it('shows genuinely missing events as absent', () => {
        render(<CompilationDetails
            compilation={entry({
                compileId: '13',
                queued,
            })}
        />);

        expect(screen.getByText('Queued').className).toContain('text-timeline-event-queue');
        expect(screen.getByText('Task').className).toContain('text-muted-foreground/60');
        expect(screen.queryByText('No attributes recorded.')).toBeNull();
        expect(screen.getAllByText('Not recorded')).toHaveLength(3);
    });
});
