import {ReportSection} from "@/features/workbench/overview/components/ReportSection.tsx";
import {StatItem} from "@/features/workbench/overview/components/StatItem.tsx";
import {LoadingState} from "@/components/common/LoadingState.tsx";
import {Badge} from "@/components/ui/badge.tsx";
import {useMethodsStatistics} from "@/features/workbench/methods/hooks/useMethodsStatistics.ts";
import {Compiler} from "@/lib/api/types/compiler.ts";
import {CompilationKind} from "@/lib/api/types/compilationKind.ts";
import {Level} from "@/lib/api/types/level.ts";
import {classificationBadge, kindBadge} from "@/lib/colors/compiler-colors.ts";
import {levelBadge} from "@/lib/colors/level-colors.ts";
import {formatCount} from "@/lib/format.ts";
import {cn} from "cn";
import type {CompiledMethodsStatistics} from "@/lib/api/types.ts";
import type {BadgeData} from "@/components/common/ClassificationBadge.tsx";

type DistributionItem = {
    label: string;
    value: number;
    badge: BadgeData;
};

type JitCompilationStatisticsProps = {
    workspaceId: string;
    sessionId: string;
}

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
    const primary = [
        {label: 'Compiled methods', value: statistics.compiledMemberCount},
        {label: 'Compilation attempts', value: statistics.compilationCount},
        {label: 'Emitted compilations', value: statistics.emittedCount},
        {label: 'Failed compilations', value: statistics.failedCount},
        {label: 'Stale compilations', value: statistics.staleCount},
    ];

    return (
        <>
            <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-5">
                {primary.map(stat => (
                    <StatItem key={stat.label} label={stat.label} value={formatCount(stat.value)}/>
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
