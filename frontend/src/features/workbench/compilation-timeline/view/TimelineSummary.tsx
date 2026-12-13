import {formatCount} from '@/lib/format.ts';
import type {TimelineSummary} from '../model/timeline.ts';

type TimelineSummaryProps = {
    summary: TimelineSummary;
};

export function TimelineSummary({summary}: TimelineSummaryProps) {
    return (
        <dl className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-6" aria-live="polite">
            <Metric label="Total events" value={summary.total} detail="queue + nmethod"/>
            <Metric label="QUEUE" value={summary.queue} detail="tasks submitted" accent="text-warning"/>
            <Metric label="NMETHOD" value={summary.nmethod} detail="code emitted"/>
            <Metric label="C1" value={summary.c1} detail="emitted by C1" accent="text-compiler-c1"/>
            <Metric label="C2" value={summary.c2} detail="emitted by C2" accent="text-compiler-c2"/>
            {summary.osr > 0 && <Metric label="OSR" value={summary.osr} detail="on-stack replacement"/>}
        </dl>
    );
}

type MetricProps = {
    label: string;
    value: number;
    detail: string;
    accent?: string;
};

function Metric({label, value, detail, accent = 'text-foreground'}: MetricProps) {
    return (
        <div className="rounded-xl border border-border bg-card px-4 py-3 shadow-sm">
            <dt className="text-xs font-medium text-muted-foreground">{label}</dt>
            <dd className={`mt-1 text-xl font-semibold tracking-tight tabular-nums ${accent}`}>
                {formatCount(value)}
            </dd>
            <dd className="mt-0.5 text-[11px] text-muted-foreground">{detail}</dd>
        </div>
    );
}