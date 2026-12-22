import {ChartNoAxesCombined} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';
import type {ParserState, SessionHeader} from '../sessionLoader.ts';
import ReportUnavailableNotice from '@/features/workbench/ReportUnavailableNotice.tsx';
import {ParserReportView} from "@/features/workbench/overview/views/ParserReportView.tsx";
import type {ReactNode} from "react";

type OverviewViewProps = {
    sessionId: string;
    session: SessionHeader | null;
    parser: ParserState;
};

type BadgeConfig = {
    variant: 'secondary' | 'outline' | 'destructive';
    className?: string;
    dotClassName: string;
};

const stateBadgeConfig: Record<SessionHeader['state'], BadgeConfig> = {
    DONE: {variant: 'secondary', className: 'bg-success/10 text-success', dotClassName: 'bg-success'},
    RUNNING: {variant: 'secondary', dotClassName: 'animate-pulse bg-foreground'},
    PENDING: {variant: 'outline', dotClassName: 'bg-muted-foreground'},
    FAILED: {variant: 'destructive', dotClassName: 'bg-destructive'},
};

const statusBadgeConfig: Record<NonNullable<SessionHeader['status']>, BadgeConfig> = {
    OK: {variant: 'secondary', className: 'bg-success/10 text-success', dotClassName: 'bg-success'},
    WARN: {variant: 'outline', className: 'border-transparent bg-warning/10 text-warning', dotClassName: 'bg-warning'},
    ERROR: {variant: 'destructive', dotClassName: 'bg-destructive'},
};

export function SessionOverviewView({sessionId, session, parser}: OverviewViewProps) {
    const sessionDisplayName = session?.name ?? sessionId;
    const logFileName = parser.status === 'success' ? parser.info.logFile : null;
    const logFormat = parser.status === 'success' && parser.info.logFormat !== 'Unknown' ? parser.info.logFormat : null;

    return (
        <div className="flex flex-col gap-3">
            <section className="overflow-hidden rounded-lg border bg-card text-card-foreground shadow-sm">
                <div className="bg-muted/50 px-3 py-3 sm:px-4">
                    <div className="flex flex-wrap items-start justify-between gap-4">
                        <div className="flex min-w-0 items-start gap-3">
                            <span
                                className="flex size-9 shrink-0 items-center justify-center rounded-md bg-card text-primary">
                                <ChartNoAxesCombined size={20}/>
                            </span>
                            <div className="min-w-0">
                                <p className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                                    JIT compilation log report
                                </p>
                                <h1 id="session-report-heading" className="mt-1 text-xl font-semibold break-all">
                                    {sessionDisplayName}
                                </h1>
                                <p className="mt-1 text-xs break-all text-muted-foreground">
                                    Session {sessionId}
                                    {logFileName ? ` · File name: ${logFileName}` : ''}
                                    {logFormat ? ` · Format: ${logFormat}` : ''}
                                </p>
                            </div>
                        </div>

                        {session && (
                            <div role="group" className="flex flex-wrap items-center gap-1.5">
                                <StateBadge state={session.state}/>
                                <StatusBadge status={session.status}/>
                            </div>
                        )}
                    </div>
                </div>
            </section>


            <Panel title="JIT Parser Report" headingId="parser-report-heading">
                {parser.status === 'unavailable' ? (
                    <ReportUnavailableNotice
                        message="Parser info becomes available after the compilation log is processed."
                    />
                ) : (
                    <ParserReportView info={parser.info}/>
                )}
            </Panel>
        </div>
    );
}

function StatusDot({className}: { className: string }) {
    return <span className={cn('size-1.5 shrink-0 rounded-full', className)}/>;
}

function StateBadge({state}: { state: SessionHeader['state'] }) {
    const {variant, className, dotClassName} = stateBadgeConfig[state];
    return (
        <Badge variant={variant} className={className}>
            <span className="uppercase">State:</span>
            <StatusDot className={dotClassName}/>
            {state}
        </Badge>
    );
}

function StatusBadge({status}: { status: SessionHeader['status'] }) {
    if (!status) return null;
    const {variant, className, dotClassName} = statusBadgeConfig[status];
    return (
        <Badge variant={variant} className={className}>
            <span className="uppercase">Status:</span>
            <StatusDot className={dotClassName}/>
            {status}
        </Badge>
    );
}

type PanelProps = {
    title: string;
    headingId: string;
    description?: ReactNode;
    className?: string;
    children: ReactNode;
};

function Panel({title, headingId, description, className, children}: PanelProps) {
    return (
        <section aria-labelledby={headingId}
                 className={cn('rounded-lg border bg-card p-3 text-card-foreground shadow-sm sm:p-4', className)}>
            <div className="mb-3">
                <h2 id={headingId} className="font-heading text-base font-semibold text-foreground">
                    {title}
                </h2>
                {description && (
                    <p className="mt-1 text-xs leading-relaxed text-muted-foreground">
                        {description}
                    </p>
                )}
            </div>
            {children}
        </section>
    );
}