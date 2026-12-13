import type {ReactNode} from 'react';
import {Link} from 'react-router';
import {Badge} from '@/components/ui/badge.tsx';
import type {CompilationTimelineEvent} from '@/lib/api/types.ts';
import {COMPILATION_TIMELINE_EVENT_TYPE_LABELS} from '@/lib/api/types/compilationTimelineEventType.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';
import {formatSeconds} from '@/lib/format.ts';

type BadgeInfo = {
    readonly label: string;
    readonly title: string;
    readonly className: string;
};

const EMPTY_VALUE = 'N/A';

type SelectedEventPanelProps = {
    event: CompilationTimelineEvent;
    sessionBaseUrl: string | null;
};

export function SelectedEventPanel({event, sessionBaseUrl}: SelectedEventPanelProps) {
    const method = event.method;

    const methodHref = method && sessionBaseUrl
        ? `${sessionBaseUrl}/methods/${encodeURIComponent(method.methodId)}`
        : null;

    const compilerBadge = event.compiler
        ? classificationBadge(event.compiler, null)
        : null;

    const compilationKindBadge = event.compilationKind
        ? kindBadge(event.compilationKind, event.compiler)
        : null;

    const compilationLevelBadge = event.level
        ? levelBadge(event.level)
        : null;

    return (
        <section className="overflow-hidden rounded-xl border border-border bg-card shadow-sm ring-1 ring-primary/10">
            <header className="border-b border-border px-4 py-3 sm:px-5">
                <p className="text-[10px] font-semibold tracking-wider text-muted-foreground uppercase">
                    Selected event
                </p>
                <h2 className="mt-1 font-semibold">
                    {COMPILATION_TIMELINE_EVENT_TYPE_LABELS[event.type]}
                </h2>
                {methodHref && method ? (
                    <Link to={methodHref}
                          title={method.name ?? undefined}
                          className="mt-1 block font-mono text-sm break-all text-primary underline decoration-dashed"
                    >
                        {method.name ?? method.methodId}
                    </Link>
                ) : (
                    <p className="mt-1 text-sm text-muted-foreground">
                        Method not resolved
                    </p>
                )}
            </header>
            <dl className="grid grid-cols-2 gap-x-4 gap-y-3 px-4 py-4 text-sm">
                <Detail label="Timestamp">
                    {formatSeconds(event.timestampSeconds)}
                </Detail>
                <Detail label="Compiler">
                    <OptionalBadge badge={compilerBadge}/>
                </Detail>
                <Detail label="Kind">
                    <OptionalBadge badge={compilationKindBadge}/>
                </Detail>
                <Detail label="Level">
                    <OptionalBadge badge={compilationLevelBadge}/>
                </Detail>
            </dl>
        </section>
    );
}

type OptionalBadgeProps = {
    badge: BadgeInfo | null;
};

function OptionalBadge({badge}: OptionalBadgeProps) {
    if (!badge) return <>{EMPTY_VALUE}</>;
    return (
        <Badge variant="ghost" title={badge.title} className={badge.className}>
            {badge.label}
        </Badge>
    );
}

type DetailProps = {
    label: string;
    children: ReactNode;
};

function Detail({label, children}: DetailProps) {
    return (
        <div className="min-w-0">
            <dt className="text-xs text-muted-foreground">{label}</dt>
            <dd className="mt-1 font-mono text-xs wrap-break-word text-foreground">{children}</dd>
        </div>
    );
}