import {type ReactNode, useMemo} from 'react';
import {Link} from 'react-router';
import {ArrowUpRight, Code} from 'lucide-react';
import type {CompilationTimelineEvent, MethodOption} from '@/lib/api/types.ts';
import {MethodSignatureDisplay} from '@/components/common/MethodSignatureDisplay.tsx';
import {buildTimelinePoints} from '../model/timeline.ts';
import {CompilationTimelineChart} from './CompilationTimelineChart.tsx';

type CompilationTimelineViewProps = {
    events: CompilationTimelineEvent[];
    methodSelector?: ReactNode;
    selectedMethod?: MethodOption | null;
    selectedMethodHref?: string | null;
};

export function CompilationTimelineView({
                                            events,
                                            methodSelector,
                                            selectedMethod,
                                            selectedMethodHref,
                                        }: CompilationTimelineViewProps) {
    const points = useMemo(() => buildTimelinePoints(events), [events]);
    const droppedCount = events.length - points.length;

    return (
        <section className="flex min-h-0 flex-col gap-4">
            <header className="flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-start sm:justify-between">
                <div className="min-w-0">
                    <h1 className="text-lg font-semibold tracking-tight">
                        Compilation Timeline
                    </h1>
                    <p className="mt-1 text-sm text-muted-foreground">
                        JIT compilation events over JVM session time.
                    </p>

                    {selectedMethod && selectedMethodHref && (
                        <SelectedMethodCard method={selectedMethod} href={selectedMethodHref}/>
                    )}
                </div>

                {methodSelector && (
                    <div className="mt-1 sm:mt-0 sm:shrink-0">
                        {methodSelector}
                    </div>
                )}
            </header>

            {points.length === 0 ? (
                <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
                    <p className="text-sm text-muted-foreground">
                        {events.length === 0
                            ? 'No compilation events recorded for this session.'
                            : 'No compilation events with a valid timestamp to plot for this session.'}
                    </p>
                </div>
            ) : (
                <>
                    {droppedCount > 0 && (
                        <p className="text-xs text-muted-foreground">
                            {droppedCount} event{droppedCount === 1 ? '' : 's'} without a valid
                            timestamp {droppedCount === 1 ? 'was' : 'were'} excluded.
                        </p>
                    )}
                    <CompilationTimelineChart points={points} selectedMethodId={selectedMethod?.methodId ?? null}/>
                </>
            )}
        </section>
    );
}

type SelectedMethodCardProps = {
    method: MethodOption;
    href: string;
};


function SelectedMethodCard({method, href}: SelectedMethodCardProps) {
    return (
        <Link
            to={href}
            className="group relative mt-3 flex w-fit max-w-full items-start gap-2.5 overflow-hidden
            rounded-md border border-border py-1.5 pl-3 pr-3 transition-colors
            hover:bg-muted/60 focus-visible:bg-muted/60 focus-visible:outline-none
            focus-visible:ring-2 focus-visible:ring-ring
            before:absolute before:inset-y-0 before:left-0 before:w-0.5
            before:bg-linear-to-b before:from-transparent before:via-primary before:to-transparent"
        >
            <Code aria-hidden className="mt-0.5 size-3.5 shrink-0 text-muted-foreground"/>
            <div className="min-w-0">
                <MethodSignatureDisplay
                    returnTypeName={method.returnTypeName}
                    paramTypeNames={method.paramTypeNames}
                    methodName={method.methodName}
                    signature={method.signature}
                />
                <span
                    className="mt-1 block text-xs text-muted-foreground opacity-0 transition-opacity
                    group-hover:opacity-100 group-focus-visible:opacity-100">
                    View method details
                </span>
            </div>
            <ArrowUpRight
                aria-hidden
                className="mt-0.5 size-3.5 shrink-0 text-muted-foreground/70 transition-colors group-hover:text-foreground"
            />
        </Link>
    );
}