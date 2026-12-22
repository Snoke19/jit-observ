import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {describe, expect, it} from 'vitest';
import {compilationTimelineEventBadge} from '@/lib/colors/compilation-timeline-event-colors.ts';
import {
    COMPILATION_TIMELINE_EVENT_TYPE_LABELS,
    CompilationTimelineEventType,
} from '@/lib/api/types/compilationTimelineEventType.ts';

const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf8');

function parseBlockVars(selector: string): Set<string> {
    const start = css.indexOf(`${selector} {`);
    if (start === -1) throw new Error(`CSS block ${selector} not found`);
    const vars = new Set<string>();
    for (const m of css.slice(start, css.indexOf('\n}', start)).matchAll(/(--[\w-]+)\s*:/g)) vars.add(m[1]);
    return vars;
}

const TOKENS = ['--timeline-event-queue', '--timeline-event-nmethod'] as const;

describe('compilationTimelineEventBadge', () => {
    it('maps QUEUE to its tint pill with the shared label', () => {
        expect(compilationTimelineEventBadge(CompilationTimelineEventType.QUEUE)).toEqual({
            className: 'bg-timeline-event-queue/10 text-timeline-event-queue',
            label: 'Queued',
            title: 'Queued — compilation task entered the compilation queue',
        });
    });

    it('maps NMETHOD to its tint pill with the shared label', () => {
        expect(compilationTimelineEventBadge(CompilationTimelineEventType.NMETHOD)).toEqual({
            className: 'bg-timeline-event-nmethod/10 text-timeline-event-nmethod',
            label: 'NMethod emitted',
            title: 'NMethod emitted — native code emitted for the compilation',
        });
    });

    it('resolves every event type through the shared labels', () => {
        for (const type of Object.values(CompilationTimelineEventType)) {
            expect(compilationTimelineEventBadge(type).label, type).toBe(COMPILATION_TIMELINE_EVENT_TYPE_LABELS[type]);
        }
    });
});

describe('timeline-event tokens in index.css', () => {
    it('defines both tokens in the light and dark theme blocks', () => {
        for (const selector of [':root', '.dark']) {
            const vars = parseBlockVars(selector);
            for (const token of TOKENS) {
                expect(vars.has(token), `${selector} is missing ${token}`).toBe(true);
            }
        }
    });

    it('exposes both tokens through @theme inline', () => {
        const start = css.indexOf('@theme inline');
        const body = css.slice(start, css.indexOf('}', start));
        for (const token of ['queue', 'nmethod']) {
            expect(body).toContain(`--color-timeline-event-${token}: var(--timeline-event-${token})`);
        }
    });
});
