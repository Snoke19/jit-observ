import type {CompiledMethodsReport} from '@/lib/api/types.ts';
import {formatBytes, formatCount} from '@/lib/format.ts';

type MethodsStatsProps = {
    report: CompiledMethodsReport;
};

type PrimaryStat = {
    label: string;
    value: string;
    title: string;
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
        },
    ];

    return (
        <section className="flex flex-col gap-3 rounded-xl bg-card px-4 py-3 lg:flex-row lg:items-center lg:gap-6">
            <div className="flex flex-wrap items-baseline gap-x-6 gap-y-3">
                {primary.map((stat) => (
                    <div key={stat.label} title={stat.title} className="min-w-0">
                        <p className="font-mono text-xl leading-none font-semibold tabular-nums text-foreground">
                            {stat.value}
                        </p>
                        <p className="mt-1 text-xs text-muted-foreground">{stat.label}</p>
                    </div>
                ))}
            </div>

            <div className="hidden lg:block lg:h-10 lg:w-px lg:shrink-0 lg:bg-border"/>

            <dl className="flex flex-wrap items-baseline gap-x-4 gap-y-1.5 text-xs text-muted-foreground">
                <SecondaryStat label="C1" value={report.c1Count} title="C1 attempts (tiers 1–3)"/>
                <SecondaryStat label="C2" value={report.c2Count} title="C2 attempts (tier 4)"/>
                <SecondaryStat label="C2N" value={report.c2nCount} title="Runtime stub compilations"/>
                <SecondaryStat label="OSR" value={report.osrCount} title="On-stack replacement attempts"/>
                <SecondaryStat label="Unfinished" value={report.unfinishedCount}
                               title="Attempts with neither an nmethod nor a completion record"/>
                <div title="Sum of recorded native sizes; compilations without an nmsize are excluded, not zeroed">
                    <dt className="sr-only">Native code (known)</dt>
                    <dd className="font-mono tabular-nums">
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

function SecondaryStat({label, value, title}: { label: string; value: number; title: string }) {
    return (
        <div title={title}>
            <dt className="sr-only">{label}</dt>
            <dd className="font-mono tabular-nums">
                <span className="text-foreground">{formatCount(value)}</span>
                {` ${label}`}
            </dd>
        </div>
    );
}
