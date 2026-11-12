import {ChartNoAxesCombined, Hourglass} from 'lucide-react';
import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';
import type {ParserState, SessionHeader} from '../hooks/useSessionWorkbench.ts';
import {Panel} from '../components/Panel.tsx';
import {ParserReport} from "@/features/workbench/views/ParserReport.tsx";

type OverviewViewProps = {
    sessionId: string;
    session: SessionHeader | null;
    parser: ParserState;
};

type ParserReportViewProps = {
    parser: ParserState;
};

export function OverviewView({sessionId, session, parser}: OverviewViewProps) {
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

            <div className="grid items-start gap-3 xl:grid-cols-1">
                <Panel title="JIT Parser Report"
                       headingId="parser-report-heading"
                       description="Raw log contents are not exposed by the API. This page organizes the persisted
                       parser report returned for this session.">
                    <ParserReportView parser={parser}/>
                </Panel>
            </div>
        </div>
    );
}

function StatusDot({className}: { className: string }) {
    return <span className={cn('size-1.5 shrink-0 rounded-full', className)}/>;
}

function ParserReportView({parser}: ParserReportViewProps) {
    if (parser.status === 'unavailable') {
        return (
            <div className="flex items-start gap-2 rounded-lg bg-muted/40 p-4 text-sm text-muted-foreground">
                <Hourglass aria-hidden="true" size={18} className="mt-0.5 shrink-0"/>
                <p>
                    Parser info becomes available after the compilation log is processed.
                </p>
            </div>
        );
    }

    return <ParserReport info={parser.info}/>;
}


function StateBadge({state}: { state: SessionHeader['state'] }) {
    switch (state) {
        case 'DONE':
            return (
                <Badge variant="secondary" className="bg-success/10 text-success">
                    <span className={'uppercase'}>State:</span>
                    <StatusDot className="bg-success"/>
                    {state}
                </Badge>
            );
        case 'RUNNING':
            return (
                <Badge variant="secondary">
                    <span className={'uppercase'}>State:</span>
                    <StatusDot className="animate-pulse bg-foreground"/>
                    {state}
                </Badge>
            );
        case 'PENDING':
            return (
                <Badge variant="outline">
                    <span className={'uppercase'}>State:</span>
                    <StatusDot className="bg-muted-foreground"/>
                    {state}
                </Badge>
            );
        case 'FAILED':
            return (
                <Badge variant="destructive">
                    <span className={'uppercase'}>State:</span>
                    <StatusDot className="bg-destructive"/>
                    {state}
                </Badge>
            );
    }
}

function StatusBadge({status}: { status: SessionHeader['status'] }) {
    if (!status) {
        return null;
    }

    switch (status) {
        case 'OK':
            return (
                <Badge variant="secondary" className="bg-success/10 text-success">
                    <span className={'uppercase'}>Status:</span>
                    <StatusDot className="bg-success"/>
                    {status}
                </Badge>
            );
        case 'WARN':
            return (
                <Badge variant="outline" className="border-transparent bg-warning/10 text-warning">
                    <span className={'uppercase'}>Status:</span>
                    <StatusDot className="bg-warning"/>
                    {status}
                </Badge>
            );
        case 'ERROR':
            return (
                <Badge variant="destructive">
                    <span className={'uppercase'}>Status:</span>
                    <StatusDot className="bg-destructive"/>
                    {status}
                </Badge>
            );
    }
}
