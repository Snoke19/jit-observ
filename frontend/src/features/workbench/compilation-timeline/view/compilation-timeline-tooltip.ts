import {classificationBadge, type ClassificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {compilationTimelineEventBadge} from '@/lib/compilation-timeline-event-colors.ts';
import {formatCount, formatDeclaration, formatSeconds, isConstructorName} from '@/lib/format.ts';
import {levelBadge, type LevelBadge} from '@/lib/level-colors.ts';
import {methodSignatureClass, splitClassName} from '@/lib/method-signature-colors.ts';
import {html, raw, type SafeHtml} from '@/lib/safe-html.ts';
import {cn} from 'cn';
import type {TimelinePoint} from '../model/timeline.ts';

const MAX_TOOLTIP_EVENTS = 10;

const PILL_CLASS =
    'inline-flex h-[18px] items-center justify-center rounded-md px-1.5 text-[10px] font-semibold leading-none tracking-[0.02em] whitespace-nowrap';

type PillBadge = ClassificationBadge | LevelBadge;

function pillHtml(badge: PillBadge): SafeHtml {
    return html`<span class="${cn(PILL_CLASS, badge.className)}" title="${badge.title}">${badge.label}</span>`;
}

type TimelineEvent = TimelinePoint['event'];
type TimelineMethod = TimelineEvent['method'];

function methodTitle(method: NonNullable<TimelineMethod>): string {
    return formatDeclaration(method, {qualifyWithSignature: true});
}

function typeSpan(text: string): SafeHtml {
    return html`<span class="${methodSignatureClass('type')}">${text}</span>`;
}

function punctuationSpan(text: string): SafeHtml {
    return html`<span class="${methodSignatureClass('punctuation')}">${text}</span>`;
}

function paramListHtml(paramTypeNames: readonly string[]): SafeHtml {
    return html`${paramTypeNames.map((paramType, index) =>
        html`${index > 0 ? punctuationSpan(', ') : ''}${typeSpan(paramType)}`)}`;
}

function classNameHtml(signature: string): SafeHtml {
    const classParts = splitClassName(signature);

    return classParts
        ? html`<span class="${methodSignatureClass('package')}">${classParts.packageName}</span>
            <span class="${methodSignatureClass('class')}">${classParts.simpleName}</span>`
        : html`<span class="${methodSignatureClass('package')}">${signature}</span>`;
}

function methodSignatureHtml(method: NonNullable<TimelineMethod>): SafeHtml {
    const returnType = isConstructorName(method.methodName) ? null : method.returnTypeName;
    const returnTypeHtml = returnType ? html`${typeSpan(returnType)} ` : raw('');
    const hasMemberName = Boolean(method.methodName?.trim());
    const classHtml = method.signature && (hasMemberName || !returnType)
        ? html`${classNameHtml(method.signature)}${hasMemberName ? punctuationSpan('.') : ''}`
        : raw('');
    const methodNameHtml = method.methodName
        ? html`<span class="${methodSignatureClass('method')}">${method.methodName}</span>`
        : raw('');
    const paramsHtml = method.paramTypeNames !== null
        ? html`${punctuationSpan('(')}${paramListHtml(method.paramTypeNames)}${punctuationSpan(')')}`
        : raw('');

    return html`${returnTypeHtml}${classHtml}${methodNameHtml}${paramsHtml}`;
}

function methodBlockHtml(method: TimelineMethod): SafeHtml {
    if (!method?.methodName?.trim() && !method?.signature?.trim()) {
        return raw('');
    }

    return html`
        <div class="min-w-0 text-xs leading-normal" title="${methodTitle(method)}">${methodSignatureHtml(method)}
        </div>`;
}

function eventBadges(event: TimelineEvent): PillBadge[] {
    return [
        event.compiler ? classificationBadge(event.compiler, null) : null,
        event.compilationKind ? kindBadge(event.compilationKind, event.compiler) : null,
        event.level ? levelBadge(event.level) : null,
    ].filter((badge): badge is PillBadge => badge !== null);
}

function metaBlockHtml(event: TimelineEvent): SafeHtml {
    const badges = eventBadges(event);
    if (!event.compileId && badges.length === 0) return raw('');

    const compileIdHtml = event.compileId
        ? html`<span class="tabular-nums">Compile ID: ${event.compileId}</span>`
        : raw('');

    return html`
        <div class="flex min-w-0 flex-wrap items-center gap-1.5 text-[11px] leading-[1.4]">
            ${compileIdHtml}${badges.map(pillHtml)}
        </div>`;
}

function compilationTimelineTooltipEventHtml(point: TimelinePoint, mutedColor?: string): SafeHtml {
    const {event} = point;
    const eventBadge = compilationTimelineEventBadge(event.type);
    const styleAttr = mutedColor ? html` style="color:${mutedColor}"` : raw('');

    return html`
        <div class="mb-2.5 flex max-w-100 min-w-0 flex-col gap-1.5 wrap-anywhere" ${styleAttr}>
            <div class="flex items-baseline justify-between gap-3 text-[11px] leading-[1.4]">
                <span class="font-medium tracking-[0.02em] whitespace-nowrap tabular-nums">Event ${formatCount(point.index)}</span>
                <span class="${cn(PILL_CLASS, eventBadge.className)}"
                      title="${eventBadge.title}">${eventBadge.label}</span>
            </div>
            ${methodBlockHtml(event.method)}
            ${metaBlockHtml(event)}
        </div>`;
}

export function compilationTimelineTooltipHtml(timestamp: number, eventsAtTimestamp: readonly TimelinePoint[], mutedColor?: string): string {
    if (eventsAtTimestamp.length === 0) return '';

    const listed = eventsAtTimestamp.slice(0, MAX_TOOLTIP_EVENTS);
    const overflow = eventsAtTimestamp.length - listed.length;

    const summaryHtml = eventsAtTimestamp.length > 1
        ? html`
                <div style="color:${mutedColor};font-size:11px;margin-bottom:2px">
                    ${formatCount(eventsAtTimestamp.length)} events at this time
                </div>`
        : raw('');

    const overflowHtml = overflow > 0
        ? html`
                <div style="color:${mutedColor}">…and ${formatCount(overflow)} more</div>`
        : raw('');

    const rowsHtml = listed.map(point => compilationTimelineTooltipEventHtml(point, mutedColor));

    return html`
        <div style="font-weight:600;margin-bottom:2px">${formatSeconds(timestamp)}</div>
        ${summaryHtml}
        ${rowsHtml}
        ${overflowHtml}
    `.value;
}