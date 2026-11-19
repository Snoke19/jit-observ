import {formatBytes, formatCount} from '@/lib/format.ts';
import {cn} from 'cn';
import type {CompiledMethodsReport} from '@/lib/api/types.ts';

type MethodsStatsProps = {
    report: CompiledMethodsReport;
};

type PrimaryStat = {
    label: string;
    value: string;
    title: string;
    tone?: 'destructive';
};

type SecondaryStatProps = {
    label: string;
    value: number;
    title: string;
    tone: StatTone;
};

type StatTone = 'info' | 'success' | 'warning' | 'stub' | 'incomplete';

const statToneClassName: Record<StatTone, string> = {
    info: 'bg-info/10 text-info',
    success: 'bg-success/10 text-success',
    warning: 'bg-warning/10 text-warning',
    stub: 'bg-chart-2/15 text-foreground',
    incomplete: 'bg-chart-4/15 text-foreground',
};

export function MethodsStats({report}: MethodsStatsProps) {
    const primary: PrimaryStat[] = [
        {
            label: 'Compiled methods',
            value: formatCount(report.compiledMemberCount),
            title: 'Distinct methods with at least one emitted nmethod',
        },
        {
            label: 'Compilation attempts',
            value: formatCount(report.compilationCount),
            title: 'All attempts recorded for the listed methods, successful or not',
        },
        {
            label: 'Emitted nmethods',
            value: formatCount(report.emittedCount),
            title: 'Attempts that installed an nmethod (includes re-compilations)',
        },
        {
            label: 'Failed compilations',
            value: formatCount(report.failedCount),
            title: 'Attempts whose completion record says success=false',
            tone: report.failedCount > 0 ? 'destructive' : undefined,
        },
    ];

    return (
        <section className="flex flex-col gap-3 rounded-xl bg-card px-4 py-3 lg:flex-row lg:items-center lg:gap-6">
            <div className="grid grid-cols-4 gap-x-4 sm:gap-x-6">
                {primary.map((stat) => (
                    <div key={stat.label} title={stat.title} className="min-w-0">
                        <p className={cn(
                            'font-mono text-xl leading-none font-semibold tabular-nums',
                            stat.tone === 'destructive' ? 'text-destructive' : 'text-foreground',
                        )}>
                            {stat.value}
                        </p>
                        <p className="mt-1 text-xs leading-tight text-muted-foreground">{stat.label}</p>
                    </div>
                ))}
            </div>

            <div className="hidden lg:block lg:h-10 lg:w-px lg:shrink-0 lg:bg-border"/>

            <dl className="flex flex-wrap items-center gap-1.5 text-xs">
                <SecondaryStat label="C1" value={report.c1Count} title="C1 attempts (tiers 1–3)" tone="info"/>
                <SecondaryStat label="C2" value={report.c2Count} title="C2 attempts (tier 4)" tone="success"/>
                <SecondaryStat label="C2N" value={report.c2nCount} title="Runtime stub compilations" tone="stub"/>
                <SecondaryStat label="OSR" value={report.osrCount} title="On-stack replacement attempts"
                               tone="warning"/>
                <SecondaryStat label="Unfinished" value={report.unfinishedCount}
                               title="Attempts with neither an nmethod nor a completion record" tone="incomplete"/>
                <div className="rounded-md bg-muted/60 px-2 py-1"
                     title="Sum of recorded native sizes; compilations without an nmsize are excluded, not zeroed">
                    <dt className="sr-only">Native code (known)</dt>
                    <dd className="font-mono tabular-nums text-muted-foreground">
                        <span className="text-foreground">{formatBytes(report.nativeBytesKnown)}</span>
                        {' native code'}
                        {report.unknownNativeSizeCount > 0 && (
                            <span className="text-muted-foreground/70">
                                {` · ${formatCount(report.unknownNativeSizeCount)} unknown size`}
                            </span>
                        )}
                    </dd>
                </div>
            </dl>
        </section>
    );
}

function SecondaryStat({label, value, title, tone}: SecondaryStatProps) {
    return (
        <div className={cn('rounded-md px-2 py-1', statToneClassName[tone])} title={title}>
            <dt className="sr-only">{label}</dt>
            <dd className="font-mono tabular-nums">
                {formatCount(value)}
                {` ${label}`}
            </dd>
        </div>
    );
}
