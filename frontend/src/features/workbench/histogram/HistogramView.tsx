import {useId} from 'react';
import {useLoaderData, useLocation, useNavigation, useRevalidator, useSearchParams} from 'react-router';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select.tsx';
import {HistogramChart} from './HistogramChart.tsx';
import {histogramLoader, parseHistogramType} from './histogramLoader.ts';
import type {HistogramType} from '@/lib/api/histograms.ts';

const HISTOGRAM_OPTIONS = [
    {value: 'compilation-times', label: 'JIT Compilation Times'},
    {value: 'bytecode-size', label: 'Bytes per Compiled Method'},
    {value: 'nativecode-size', label: 'Native Bytes per Compiled Method'},
] as const satisfies readonly { value: HistogramType; label: string }[];

export default function HistogramView() {
    const loaderData = useLoaderData<typeof histogramLoader>();
    const [searchParams, setSearchParams] = useSearchParams();
    const revalidator = useRevalidator();
    const navigation = useNavigation();
    const location = useLocation();
    const selectLabelId = useId();

    const selectedType = parseHistogramType(searchParams.get('type'));

    const isRefetching =
        (navigation.state === 'loading' && navigation.location?.pathname === location.pathname) ||
        revalidator.state !== 'idle';

    const handleTypeChange = (next: string | null) => {
        if (next === null || next === selectedType) return;
        setSearchParams(prev => {
            const params = new URLSearchParams(prev);
            params.set('type', next);
            params.delete('binCount');
            return params;
        });
    };

    return (
        <section className="flex min-h-0 flex-col gap-4">
            <header className="flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-start sm:justify-between">
                <div className="min-w-0">
                    <h1 className="text-lg font-semibold tracking-tight">
                        Histogram
                    </h1>
                    <p className="mt-1 text-sm text-muted-foreground">
                        Distribution of JIT compilation durations and compiled code sizes.
                    </p>
                </div>

                <div className="flex flex-wrap items-center gap-4 sm:mt-1 sm:shrink-0">
                    <div className="flex items-center gap-2">
                        <span id={selectLabelId} className="text-sm font-medium text-muted-foreground">Display:</span>
                        <Select value={selectedType} onValueChange={handleTypeChange} items={HISTOGRAM_OPTIONS}>
                            <SelectTrigger type="button" className="w-64" aria-labelledby={selectLabelId}>
                                <SelectValue/>
                            </SelectTrigger>
                            <SelectContent>
                                {HISTOGRAM_OPTIONS.map(option => (
                                    <SelectItem key={option.value} value={option.value}>
                                        {option.label}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>
                    </div>

                    {isRefetching && (
                        <span className="text-xs text-muted-foreground animate-pulse" aria-live="polite">
                            Updating…
                        </span>
                    )}
                </div>
            </header>

            {loaderData.data.length === 0 ? (
                <div className="rounded-lg border border-dashed border-border px-6 py-12 text-center">
                    <p className="text-sm text-muted-foreground">
                        No histogram data available for this session.
                    </p>
                </div>
            ) : (
                <div className={isRefetching ? 'opacity-50 transition-opacity' : 'transition-opacity'}>
                    <HistogramChart data={loaderData.data} histogramType={loaderData.histogramType}/>
                </div>
            )}
        </section>
    );
}
