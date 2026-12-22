import {
    formatCount,
    formatDeclaration,
    formatSeconds,
    type MethodDeclaration,
    methodDeclarationParts
} from '@/lib/format.ts';
import {attr, html, raw, type SafeHtml} from '@/lib/safe-html.ts';
import {cn} from 'cn';
import type {TimelinePoint} from '../model/timeline.ts';
import {methodSignatureClass, type MethodSignaturePart, splitClassName} from "@/lib/colors/method-signature-colors.ts";
import {classificationBadge, kindBadge} from "@/lib/colors/compiler-colors.ts";
import {levelBadge} from "@/lib/colors/level-colors.ts";
import {compilationTimelineEventBadge} from "@/lib/colors/compilation-timeline-event-colors.ts";

const PILL_CLASS =
    'inline-flex h-[18px] items-center justify-center rounded-md px-1.5 text-[10px] font-semibold leading-none tracking-[0.02em] whitespace-nowrap';

type Badge = {
    className: string;
    label: string;
    title: string;
};

type TimelineEvent = TimelinePoint['event'];

function pillHtml(badge: Badge): SafeHtml {
    return html`<span class="${cn(PILL_CLASS, badge.className)}" title="${badge.title}">${badge.label}</span>`;
}

function partSpan(part: MethodSignaturePart, text: string): SafeHtml {
    return html`<span class="${methodSignatureClass(part)}">${text}</span>`;
}

function paramListHtml(paramTypeNames: readonly string[]): SafeHtml {
    return html`${paramTypeNames.map((paramType, index) =>
        html`${index > 0 && partSpan('punctuation', ', ')}${partSpan('type', paramType)}`)}`;
}

function classNameHtml(signature: string): SafeHtml {
    const classParts = splitClassName(signature);
    return classParts
        ? html`${partSpan('package', classParts.packageName)}${partSpan('class', classParts.simpleName)}`
        : partSpan('package', signature);
}

function methodSignatureHtml(method: MethodDeclaration): SafeHtml {
    const {returnTypeName, methodName, signature, paramTypeNames} = methodDeclarationParts(method);
    const returnTypeHtml = returnTypeName ? html`${partSpan('type', returnTypeName)} ` : raw('');
    const hasMemberName = Boolean(methodName);
    const classHtml = signature && (hasMemberName || !returnTypeName)
        ? html`${classNameHtml(signature)}${hasMemberName ? partSpan('punctuation', '.') : raw('')}`
        : raw('');
    const methodNameHtml = methodName ? partSpan('method', methodName) : raw('');
    const paramsHtml = paramTypeNames !== null
        ? html`${partSpan('punctuation', '(')}${paramListHtml(paramTypeNames)}${partSpan('punctuation', ')')}`
        : raw('');
    return html`${returnTypeHtml}${classHtml}${methodNameHtml}${paramsHtml}`;
}

function methodBlockHtml(method: MethodDeclaration | null | undefined): SafeHtml {
    if (!method) return raw('');
    const {methodName, signature} = methodDeclarationParts(method);
    if (!methodName && !signature) return raw('');

    return html`
        <div class="min-w-0 text-xs leading-normal" title="${formatDeclaration(method, {qualifyWithSignature: true})}">
            ${methodSignatureHtml(method)}
        </div>`;
}

function eventBadges(event: TimelineEvent): Badge[] {
    const badges: Badge[] = [];
    if (event.compiler) badges.push(classificationBadge(event.compiler, null));
    if (event.compilationKind) badges.push(kindBadge(event.compilationKind, event.compiler));
    if (event.level) badges.push(levelBadge(event.level));
    return badges;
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

    return html`
        <div class="mb-2.5 flex max-w-100 min-w-0 flex-col gap-1.5 wrap-anywhere"
             ${attr('style', mutedColor && `color:${mutedColor}`)}>
            <div class="flex items-baseline justify-between gap-3 text-[11px] leading-[1.4]">
                <span class="font-medium tracking-[0.02em] whitespace-nowrap tabular-nums">Event ${formatCount(point.index)}</span>
                ${pillHtml(compilationTimelineEventBadge(event.type))}
            </div>
            ${methodBlockHtml(event.method)}
            ${metaBlockHtml(event)}
        </div>`;
}

export function compilationTimelineTooltipHtml(timestamp: number, eventsAtTimestamp: readonly TimelinePoint[], mutedColor?: string): string {
    if (eventsAtTimestamp.length === 0) return '';

    const summaryHtml = eventsAtTimestamp.length > 1
        ? html`
                <div class="mb-0.5 text-[11px]" ${attr('style', mutedColor && `color:${mutedColor}`)}>
                    ${formatCount(eventsAtTimestamp.length)} events at this time
                </div>`
        : raw('');

    const rowsHtml = eventsAtTimestamp.map(point => compilationTimelineTooltipEventHtml(point, mutedColor));

    return html`
        <div class="mb-0.5 font-semibold">${formatSeconds(timestamp)}</div>
        ${summaryHtml}
        ${rowsHtml}
    `.value;
}