import {useLoaderData, useLocation, useNavigation, useRevalidator} from 'react-router';
import {codeCacheLoader} from './codeCacheLoader.ts';
import {CodeCacheChart} from './CodeCacheChart.tsx';

export default function CodeCacheView() {
    const loaderData = useLoaderData<typeof codeCacheLoader>();
    const revalidator = useRevalidator();
    const navigation = useNavigation();
    const location = useLocation();

    const isRefetching =
        (navigation.state === 'loading' && navigation.location?.pathname === location.pathname) ||
        revalidator.state !== 'idle';

    const hasCompilationEvents = loaderData.data.some(event => event.type === 'COMPILATION');

    return (
        <section className="flex min-h-0 flex-col gap-4" aria-busy={isRefetching}>
            <header className="flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-start sm:justify-between">
                <div className="min-w-0">
                    <h1 className="text-lg font-semibold tracking-tight">Code Cache</h1>
                    <p className="mt-1 text-sm text-muted-foreground">
                        Free code cache capacity over JVM uptime, sampled at compilation events.
                    </p>
                </div>
                {isRefetching && (
                    <span className="text-xs text-muted-foreground animate-pulse self-end sm:self-auto"
                          aria-live="polite">
                        Updating...
                    </span>
                )}
            </header>

            {!hasCompilationEvents ? (
                <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
                    <p className="text-sm text-muted-foreground">
                        No code cache measurements available for this session.
                    </p>
                </div>
            ) : (
                <div className={isRefetching ? 'opacity-50 transition-opacity' : 'transition-opacity'}>
                    <CodeCacheChart data={loaderData.data}/>
                </div>
            )}
        </section>
    );
}
