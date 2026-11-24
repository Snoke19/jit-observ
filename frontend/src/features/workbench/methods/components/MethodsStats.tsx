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
    tone?: 'destructive';
};

type SecondaryStatProps = {
    label: string;
    value: number;
    title: string;
    pillClassName: string;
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
            title: 'Attempts recorded as failed: a failure record on the task, or success=false on its completion record',
            tone: report.failedCount > 0 ? 'destructive' : undefined,
        },
    ];
    const secondary: SecondaryStatProps[] = [
        ...Object.values(Compiler).flatMap((compiler) => {
            const value = report.compilersCount[compiler];
            const badge = classificationBadge(compiler, null);
            return value === undefined ? [] : [{
                label: badge.label,
                value,
                title: badge.title,
                pillClassName: badge.className
            }];
        }),
        ...Object.values(CompilationKind).flatMap((kind) => {
            const value = report.compilationKindsCount[kind];
            const badge = kindBadge(kind);
            return value === undefined ? [] : [{
                label: badge.label,
                value,
                title: badge.title,
                pillClassName: badge.className
            }];
        }),
        ...Object.values(Level).flatMap((level) => {
            const value = report.levelsCount[level];
            const badge = levelBadge(level);
            return value === undefined ? [] : [{
                label: badge.label,
                value,
                title: badge.title,
                pillClassName: badge.className
            }];
        }),
    ];

    return (
        <section
            className="flex flex-col gap-3 rounded-xl bg-card px-4 py-3 lg:h-18 lg:flex-row lg:items-center lg:gap-6 lg:overflow-hidden">
            <div className="grid shrink-0 grid-cols-4 gap-x-4 sm:gap-x-6">
                {primary.map((stat) => (
                    <div key={stat.label} title={stat.title} className="min-w-0">
                        <p className={cn(
                            'font-mono text-xl leading-none font-semibold tabular-nums',
                            stat.tone === 'destructive' ? 'text-destructive' : 'text-foreground',
                        )}>
                            {stat.value}
                        </p>
                        <p className="mt-1 whitespace-nowrap text-xs leading-tight text-muted-foreground">{stat.label}</p>
                    </div>
                ))}
            </div>

            <div className="hidden lg:block lg:h-10 lg:w-px lg:shrink-0 lg:bg-border"/>

            <dl className="flex flex-wrap items-center gap-1.5 whitespace-nowrap text-xs"
                aria-label="Compilation classifications">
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
