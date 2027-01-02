import {ReportSection} from "@/features/workbench/overview/components/ReportSection.tsx";
import {LoadingState} from "@/components/common/LoadingState.tsx";
import {Badge} from "@/components/ui/badge.tsx";
import {useMethodsStatistics} from "@/features/workbench/methods/hooks/useMethodsStatistics.ts";
import {Compiler} from "@/lib/api/types/compiler.ts";
import {CompilationKind} from "@/lib/api/types/compilationKind.ts";
import {Level} from "@/lib/api/types/level.ts";
import {formatCount} from "@/lib/format.ts";
import {cn} from "cn";
import type {CompiledMethodsStatistics} from "@/lib/api/types.ts";
import type {BadgeData} from "@/components/common/ClassificationBadge.tsx";
import {levelBadge} from "@/lib/badge/level-badge.ts";
import {classificationBadge, kindBadge} from "@/lib/badge/compiler-badges.ts";
import {Popover, PopoverContent, PopoverDescription, PopoverTrigger} from "@/components/ui/popover";
import {Button} from "@/components/ui/button.tsx";
import {Info} from "lucide-react";

type PrimaryStat = {
    label: string;
    value: string;
    title: string;
    tone?: 'destructive' | 'stale';
};

type DistributionItem = {
    label: string;
    value: number;
    badge: BadgeData;
};

type JitCompilationStatisticsProps = {
    workspaceId: string;
    sessionId: string;
}

type StatTone = 'destructive' | 'stale';

const TONE_CLASS: Record<StatTone, string> = {
    destructive: 'text-destructive',
    stale: 'text-compiler-stale',
};

export function JitCompilationStatistics({workspaceId, sessionId}: JitCompilationStatisticsProps) {
    const state = useMethodsStatistics({workspaceId, sessionId, refreshSignal: 0});

    return (
        <ReportSection title="JIT compilation statistics">
            {state.kind === 'initial' ? (
                <LoadingState label="Loading JIT compilation statistics..." className="text-sm text-muted-foreground"/>
            ) : state.kind === 'error' ? (
                <p className="text-sm text-muted-foreground">JIT compilation statistics are unavailable.</p>
            ) : (
                <Statistics statistics={state.statistics}/>
            )}
        </ReportSection>
    );
}

function Statistics({statistics}: { statistics: CompiledMethodsStatistics }) {
    const primary: PrimaryStat[] = [
        {
            label: 'Compiled methods',
            value: formatCount(statistics.compiledMemberCount),
            title: 'The number of distinct methods that have at least one emitted nmethod during the session. ' +
                'A method is counted only once, regardless of how many times it was compiled or recompiled.',
        },
        {
            label: 'Compilation attempts',
            value: formatCount(statistics.compilationCount),
            title: 'The total number of compilation attempts recorded across all methods during the session. ' +
                'Includes successful, failed, and stale attempts, as well as recompilations of the same method.',
        },
        {
            label: 'Emitted nmethods',
            value: formatCount(statistics.emittedCount),
            title: 'The total number of compilation attempts that produced an emitted nmethod during the session. ' +
                'Includes recompilations of the same method.',
        },
        {
            label: 'Failed compilations',
            value: formatCount(statistics.failedCount),
            title: 'The total number of compilation attempts whose completion record reported failure (success=false). ' +
                'Includes failed recompilation attempts, and may overlap with stale compilations.',
            tone: statistics.failedCount > 0 ? 'destructive' : undefined,
        },
        {
            label: 'Stale compilations',
            value: formatCount(statistics.staleCount),
            title: 'Counts compilation attempts whose task failure reason is exactly `stale task`. ' +
                'A method may have multiple stale compilation attempts, each counted separately.',
            tone: statistics.staleCount > 0 ? 'stale' : undefined,
        },
    ];

    return (
        <>
            <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-5">
                {primary.map(stat => (
                    <div key={stat.label} className="rounded-lg bg-muted/40 p-2.5">
                        <p className={cn(
                            'mt-1 text-lg font-semibold tabular-nums',
                            stat.tone ? TONE_CLASS[stat.tone] : 'text-foreground',
                        )}>
                            {stat.value}
                        </p>
                        <div
                            className="items-center gap-1.5 font-mono text-xs tracking-wider text-muted-foreground">
                            <span>{stat.label}</span>

                            {stat.title && (
                                <Popover>
                                    <PopoverTrigger
                                        render={
                                            <Button variant="ghost" size="icon-xs"
                                                    className="text-muted-foreground hover:text-foreground">
                                                <Info/>
                                            </Button>
                                        }
                                    />
                                    <PopoverContent align="start" className="w-64 p-3">
                                        <PopoverDescription>
                                            {stat.title}
                                        </PopoverDescription>
                                    </PopoverContent>
                                </Popover>
                            )}
                        </div>
                    </div>
                ))}
            </div>
            <div className="grid gap-3 lg:grid-cols-3">
                <Distribution
                    label="Compiler distribution"
                    items={buildDistribution(Object.values(Compiler), statistics.compilersCount, compiler => classificationBadge(compiler, null))}
                />
                <Distribution
                    label="Compilation kind distribution"
                    items={buildDistribution(Object.values(CompilationKind), statistics.compilationKindsCount, kindBadge)}
                />
                <Distribution
                    label="Compilation level distribution"
                    items={buildDistribution(Object.values(Level), statistics.levelsCount, levelBadge)}
                />
            </div>
        </>
    );
}

function buildDistribution<K extends string>(values: readonly K[],
                                             counts: Partial<Record<K, number>>,
                                             badgeFor: (value: K) => BadgeData): DistributionItem[] {
    return values.flatMap(value => {
        const count = counts[value];
        return count === undefined ? [] : [{label: value, value: count, badge: badgeFor(value)}];
    });
}

function Distribution({label, items}: { label: string; items: DistributionItem[] }) {
    return (
        <div className="rounded-lg bg-muted/40 p-2.5">
            <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">{label}</h4>
            {items.length > 0 ? (
                <ul className="mt-2 flex flex-wrap gap-1.5">
                    {items.map(item => (
                        <li key={item.label}>
                            <Badge
                                variant="ghost"
                                title={item.badge.title}
                                className={cn('gap-1.5 font-mono tabular-nums', item.badge.className)}
                            >
                                {formatCount(item.value)} {item.badge.label}
                            </Badge>
                        </li>
                    ))}
                </ul>
            ) : (
                <p className="mt-2 text-xs text-muted-foreground">No recorded compilation classifications</p>
            )}
        </div>
    );
}
