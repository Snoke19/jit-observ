import {useLocation, useNavigation, useParams, useRevalidator} from 'react-router';
import {formatBytes, formatCount} from '@/lib/format.ts';
import {cn} from 'cn';
import {Compiler} from '@/lib/api/types/compiler.ts';
import {CompilationKind} from '@/lib/api/types/compilationKind.ts';
import {Level} from '@/lib/api/types/level.ts';
import {classificationBadge, kindBadge} from '@/lib/colors/compiler-colors.ts';
import {levelBadge} from '@/lib/colors/level-colors.ts';
import {LoadingState} from '@/components/common/LoadingState.tsx';
import {useMethodsStatistics} from '../hooks/useMethodsStatistics.ts';
import {useRefreshToken} from '../hooks/useRefreshToken.ts';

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
            title: 'Session-wide: Distinct methods with at least one emitted nmethod',
        },
        {
            label: 'Compilation attempts',
            value: formatCount(statistics.compilationCount),
            title: 'Session-wide: All attempts recorded for the session methods, successful or not',
        },
        {
            label: 'Emitted nmethods',
            value: formatCount(statistics.emittedCount),
            title: 'Session-wide: Attempts that installed an nmethod (includes re-compilations)',
        },
        {
            label: 'Failed compilations',
            value: formatCount(statistics.failedCount),
            title: 'Session-wide: Attempts whose completion record reported failure (success=false). Independent of stale attempts',
            tone: statistics.failedCount > 0 ? 'destructive' : undefined,
        },
        {
            label: 'Stale compilations',
            value: formatCount(statistics.staleCount),
            title: 'Session-wide: Attempts whose failure reason is exactly "stale task". A stale attempt may also be task-failed',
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
