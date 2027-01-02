import {useLocation, useNavigation, useParams, useRevalidator} from 'react-router';
import {formatBytes, formatCount} from '@/lib/format.ts';
import {cn} from 'cn';
import {Compiler} from '@/lib/api/types/compiler.ts';
import {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {Level} from '@/lib/api/types/level.ts';
import {LoadingState} from '@/components/common/LoadingState.tsx';
import {useMethodsStatistics} from '../hooks/useMethodsStatistics.ts';
import {useRefreshToken} from '../hooks/useRefreshToken.ts';
import {levelBadge} from "@/lib/badge/level-badge.ts";
import {classificationBadge, kindBadge} from "@/lib/badge/compiler-badges.ts";
import {Popover, PopoverContent, PopoverTrigger} from "@/components/ui/popover.tsx";
import {Button} from "@/components/ui/button.tsx";
import {Info} from "lucide-react";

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

export function StatisticsPanel() {
    const {workspaceId, sessionId} = useParams();
    const revalidate = useRevalidator();
    const location = useLocation();
    const navigation = useNavigation();

    if (!workspaceId || !sessionId) {
        throw new Error('StatisticsPanel rendered outside its route: workspaceId and sessionId are required');
    }

    const sameUrlNavigation =
        navigation.state === 'loading' &&
        navigation.location?.pathname === location.pathname &&
        navigation.location.search === location.search &&
        navigation.location.hash === location.hash;

    const refreshSignal = useRefreshToken(
        revalidate.state === 'loading' || sameUrlNavigation,
    );

    const statisticsState = useMethodsStatistics({workspaceId, sessionId, refreshSignal});

    if (statisticsState.kind === 'initial') {
        return <LoadingState label="Loading statistics..."/>;
    }

    if (statisticsState.kind === 'error') {
        throw statisticsState.error;
    }

    const {statistics} = statisticsState;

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
            title: 'The number of distinct methods that produced at least one nmethod during the session. ' +
                'Each method is counted only once, regardless of how many times it was compiled or recompiled.',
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
        ...buildSecondaryStats(Object.values(Compiler), statistics.compilersCount, c => classificationBadge(c, null)),
        ...buildSecondaryStats(Object.values(CompilationKind), statistics.compilationKindsCount, kindBadge),
        ...buildSecondaryStats(Object.values(Level), statistics.levelsCount, levelBadge),
    ];

    return (
        <div className="flex flex-col gap-3 rounded-xl bg-card px-4 py-3 lg:flex-row lg:items-center lg:gap-6">
            <div className="grid shrink-0 grid-cols-2 gap-x-4 gap-y-3 sm:grid-cols-3 sm:gap-x-6 xl:grid-cols-5">
                {primary.map((stat) => (
                    <div key={stat.label} title={stat.title} className="min-w-0">
                        <p className={cn(
                            'font-mono text-xl leading-none font-semibold tabular-nums',
                            stat.tone ? PRIMARY_TONE_CLASS[stat.tone] : 'text-foreground',
                        )}>
                            {stat.value}
                        </p>

                        <div className="mt-1 flex items-center gap-1">
                            <p className="whitespace-nowrap text-xs leading-tight text-muted-foreground">
                                {stat.label}
                            </p>
                            <Popover>
                                <PopoverTrigger
                                    render={
                                        <Button type="button"
                                                variant="ghost"
                                                size="icon-xs"
                                                className="text-muted-foreground hover:text-foreground"
                                        >
                                            <Info aria-hidden="true"/>
                                        </Button>
                                    }
                                />
                                <PopoverContent align="start" className="w-64 p-3">
                                    <div className="space-y-1">
                                        <p className="text-sm text-muted-foreground">
                                            {stat.title}
                                        </p>
                                    </div>
                                </PopoverContent>
                            </Popover>
                        </div>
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
                        <span className="text-foreground">{formatBytes(statistics.nativeBytesKnown)}</span>
                        {' native code'}
                    </dd>
                </div>
            </dl>
        </div>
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
