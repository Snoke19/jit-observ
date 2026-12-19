import {formatBytes, formatCount} from '@/lib/format.ts';
import {cn} from 'cn';
import type {CompiledMethodsReport} from '@/lib/api/types.ts';
import {Compiler} from '@/lib/api/types/compiler.ts';
import {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {Level} from '@/lib/api/types/level.ts';
import {classificationBadge, kindBadge} from '@/lib/compiler-colors.ts';
import {levelBadge} from '@/lib/level-colors.ts';

type MethodsStatsProps = {
    report: CompiledMethodsReport;
};

type PrimaryStat = {
    label: string;
    value: string;
    title: string;
    tone?: 'destructive' | 'stale';
};

type SecondaryStatProps = {
    label: string;
    value: number;
    title: string;
    pillClassName: string;
};

const PRIMARY_TONE_CLASS = {
    destructive: 'text-destructive',
    stale: 'text-compiler-stale',
} as const;

export function MethodsStats({report}: MethodsStatsProps) {
    const primary: PrimaryStat[] = [
        {
            label: 'Compiled methods',
            value: formatCount(report.compiledMemberCount),
            title: 'On this page: Distinct methods with at least one emitted nmethod',
        },
        {
            label: 'Compilation attempts',
            value: formatCount(report.compilationCount),
            title: 'On this page: All attempts recorded for the listed methods, successful or not',
        },
        {
            label: 'Emitted nmethods',
            value: formatCount(report.emittedCount),
            title: 'On this page: Attempts that installed an nmethod (includes re-compilations)',
        },
        {
            label: 'Failed compilations',
            value: formatCount(report.failedCount),
            title: 'On this page: Attempts whose completion record reported failure (success=false). Independent of stale attempts',
            tone: report.failedCount > 0 ? 'destructive' : undefined,
        },
        {
            label: 'Stale compilations',
            value: formatCount(report.staleCount),
            title: 'On this page: Attempts whose failure reason is exactly "stale task". A stale attempt may also be task-failed',
            tone: report.staleCount > 0 ? 'stale' : undefined,
        },
    ];

    function buildSecondaryStats<K extends string>(values: readonly K[],
                                                   counts: Partial<Record<K, number>>,
                                                   badgeFor: (key: K) => {
                                                       label: string;
                                                       title: string;
                                                       className: string
                                                   }): SecondaryStatProps[] {
        return values.flatMap(key => {
            const value = counts[key];
            if (value === undefined) return [];

            const badge = badgeFor(key);
            return [{label: badge.label, value, title: badge.title, pillClassName: badge.className}];
        });
    }

    const secondary: SecondaryStatProps[] = [
        ...buildSecondaryStats(Object.values(Compiler), report.compilersCount, c => classificationBadge(c, null)),
        ...buildSecondaryStats(Object.values(CompilationKind), report.compilationKindsCount, kindBadge),
        ...buildSecondaryStats(Object.values(Level), report.levelsCount, levelBadge),
    ];

    return (
        <section
            className="flex flex-col gap-3 rounded-xl bg-card px-4 py-3 lg:flex-row lg:items-center lg:gap-6">
            <p className="self-start text-[10px] font-semibold uppercase tracking-wider text-muted-foreground lg:self-center">
                This page
            </p>
            <div
                className="grid shrink-0 grid-cols-2 gap-x-4 gap-y-3 sm:grid-cols-3 sm:gap-x-6 xl:grid-cols-5">
                {primary.map((stat) => (
                    <div key={stat.label} title={stat.title} className="min-w-0">
                        <p className={cn(
                            'font-mono text-xl leading-none font-semibold tabular-nums',
                            stat.tone ? PRIMARY_TONE_CLASS[stat.tone] : 'text-foreground',
                        )}>
                            {stat.value}
                        </p>
                        <p className="mt-1 whitespace-nowrap text-xs leading-tight text-muted-foreground">{stat.label}</p>
                    </div>
                ))}
            </div>

            <div className="hidden lg:block lg:h-10 lg:w-px lg:shrink-0 lg:bg-border"/>

            <dl className="flex flex-wrap items-center gap-1.5 whitespace-nowrap text-xs">
                {secondary.map((stat) => <SecondaryStat key={stat.label} {...stat}/>)}
                <div className="inline-flex w-fit shrink-0 rounded-md bg-muted/60 px-2 py-1"
                     title="Sum of recorded native sizes; compilations without an nmsize are excluded, not zeroed">
                    <dt className="sr-only">Native code (known)</dt>
                    <dd className="font-mono tabular-nums text-muted-foreground">
                        <span className="text-foreground">{formatBytes(report.nativeBytesKnown)}</span>
                        {' native code'}
                    </dd>
                </div>
            </dl>
        </section>
    );
}

function SecondaryStat({label, value, title, pillClassName}: SecondaryStatProps) {
    return (
        <div className={cn('inline-flex w-fit shrink-0 rounded-md px-2 py-1', pillClassName)} title={title}>
            <dt className="sr-only">{label}</dt>
            <dd className="font-mono tabular-nums">
                {formatCount(value)}
                {` ${label}`}
            </dd>
        </div>
    );
}
