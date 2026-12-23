import {cleanup, render, screen, within} from '@testing-library/react';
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

function stage(name: string): HTMLElement {
    const element = screen.getByText(name).closest('li');
    if (element === null) throw new Error(`Missing ${name} stage`);
    return element;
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

    it('renders additional tags in their owning records with all attributes', () => {
        render(<CompilationDetails compilation={entry({
            queued: {
                ...queued, additionalTags: [
                    {
                        tagName: 'queued_parse',
                        attributes: {success: '1', reason: 'inline'},
                        children: [{tagName: 'queued_leaf', attributes: {value: '42'}, children: []}],
                    },
                ]
            },
            task: {
                ...task, additionalTags: [
                    {tagName: 'task_parse', attributes: {phase: 'compile'}, children: []},
                    {tagName: 'task_without_attributes', attributes: {}, children: []},
                ]
            },
            taskDone: {
                ...taskDone, additionalTags: [
                    {tagName: 'done_parse', attributes: {done_detail: 'yes'}, children: []},
                ]
            },
            nmethod: {
                ...nmethod, additionalTags: [
                    {tagName: 'nmethod_parse', attributes: {address: '0x1'}, children: []},
                ]
            },
        })}/>);

        const queuedContent = within(stage('Queued'));
        const taskContent = within(stage('Task'));
        const doneContent = within(stage('Task Done'));
        const nmethodContent = within(stage('Nmethod'));

        expect(queuedContent.getByText('queued_parse')).not.toBeNull();
        expect(queuedContent.getByText('success')).not.toBeNull();
        expect(queuedContent.getByText('1')).not.toBeNull();
        expect(queuedContent.getByText('reason')).not.toBeNull();
        expect(queuedContent.getByText('inline')).not.toBeNull();
        expect(queuedContent.getByText('queued_leaf')).not.toBeNull();
        expect(queuedContent.getByText('value')).not.toBeNull();
        expect(queuedContent.getByText('42')).not.toBeNull();

        expect(taskContent.getByText('task_parse')).not.toBeNull();
        expect(taskContent.getByText('phase')).not.toBeNull();
        expect(taskContent.getByText('compile')).not.toBeNull();
        expect(taskContent.getByText('task_without_attributes')).not.toBeNull();
        expect(taskContent.queryByText('No additional attributes.')).toBeNull();

        expect(doneContent.getByText('done_parse')).not.toBeNull();
        expect(doneContent.getByText('done_detail')).not.toBeNull();
        expect(doneContent.getByText('yes')).not.toBeNull();

        expect(nmethodContent.getByText('nmethod_parse')).not.toBeNull();
        expect(nmethodContent.getByText('address')).not.toBeNull();
        expect(nmethodContent.getByText('0x1')).not.toBeNull();

        expect(queuedContent.queryByText('task_parse')).toBeNull();
        expect(taskContent.queryByText('done_parse')).toBeNull();
        expect(doneContent.queryByText('nmethod_parse')).toBeNull();
        expect(nmethodContent.queryByText('queued_parse')).toBeNull();
    });

    it('renders no additional-tag UI for null, missing, or empty collections', () => {
        render(<CompilationDetails compilation={entry({
            queued: {...queued, additionalTags: null as unknown as []},
            task: {...task, additionalTags: undefined as unknown as []},
            taskDone: {...taskDone, additionalTags: []},
            nmethod: {...nmethod, additionalTags: []},
        })}/>);

        expect(screen.queryByText('Additional tags')).toBeNull();
        expect(screen.queryByText('No additional tags')).toBeNull();
    });
});
