import {memo, type ReactNode, useMemo, useState} from 'react';
import type {Attempt} from './types.ts';
import {CompilationDetails} from '../CompilationDetails.tsx';
import {CompileTimelineChart} from '@/features/workbench/methods/details/view/timeline/CompileTimelineChart.tsx';
import {chartTheme} from '@/lib/charts/chart-theme.ts';
import {chartPaintColor} from '@/lib/charts/chart-style.ts';
import {
    TIMELINE_FAILED_MARKER_COLOR,
    TIMELINE_INSTALLED_MARKER_COLOR,
    TIMELINE_QUEUE_COLOR,
} from '@/lib/colors/timeline-colors.ts';
import {cn} from 'cn';
import {useThemeRevision} from "@/hooks/useThemeRevision.ts";

const FRAME_CLASS = 'mt-3 flex max-h-96 overflow-y-auto overflow-x-hidden rounded-[10px] border border-border';

type TimelineTrackProps = {
    attempts: Attempt[];
};

export const TimelineTrack = memo(function TimelineTrack({attempts}: TimelineTrackProps) {
    const [selectedAttemptKey, setSelectedAttemptKey] = useState<string | null>(() => attempts[0]?.key ?? null);

    const effectiveSelectedKey = useMemo(() => {
        if (attempts.length === 0) return null;
        return attempts.some(attempt => attempt.key === selectedAttemptKey) ? selectedAttemptKey : attempts[0].key;
    }, [attempts, selectedAttemptKey]);

    const selectedAttempt = attempts.find(attempt => attempt.key === effectiveSelectedKey) ?? null;

    return (
        <div>
            <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <TimelineLegend/>
            </div>

            {attempts.length === 0 ? <EmptyState/> : (
                <div className={FRAME_CLASS}>
                    <CompileTimelineChart
                        data={attempts}
                        selectedAttemptKey={effectiveSelectedKey}
                        onSelect={setSelectedAttemptKey}
                    />
                </div>
            )}

            {selectedAttempt
                ? <CompilationDetails compilation={selectedAttempt.entry}/>
                : <EmptyDetails/>}
        </div>
    );
});

function TimelineLegend() {
    const themeRevision = useThemeRevision();

    const colors = useMemo(() => {
        void themeRevision; // recompute when the theme class changes
        const theme = chartTheme();
        return {
            queued: chartPaintColor(theme, TIMELINE_QUEUE_COLOR) ?? theme.muted,
            installed: chartPaintColor(theme, TIMELINE_INSTALLED_MARKER_COLOR),
            failed: chartPaintColor(theme, TIMELINE_FAILED_MARKER_COLOR),
        };
    }, [themeRevision]);

    return (
        <ul className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
            <LegendItem swatch={<BarSwatch color={colors.queued}/>} label="Queued"/>
            <LegendItem swatch={<BarSwatch className="bg-muted-foreground/40"/>} label="Compiling (color = tier)"/>
            <LegendItem swatch={<DotSwatch color={colors.installed}/>} label="Installed"/>
            <LegendItem swatch={<DiamondSwatch color={colors.failed}/>} label="Failed"/>
        </ul>
    );
}

function LegendItem({swatch, label}: { swatch: ReactNode; label: string }) {
    return (
        <li className="flex items-center gap-1.5">
            {swatch}
            <span>{label}</span>
        </li>
    );
}

function BarSwatch({color, className}: { color?: string; className?: string }) {
    return (
        <span
            aria-hidden
            className={cn('h-1.5 w-4 rounded-full', className)}
            style={color ? {backgroundColor: color} : undefined}
        />
    );
}

function DotSwatch({color}: { color?: string }) {
    return <span aria-hidden className="size-2 rounded-full" style={{backgroundColor: color}}/>;
}

function DiamondSwatch({color}: { color?: string }) {
    return <span aria-hidden className="size-2 rotate-45" style={{backgroundColor: color}}/>;
}

function EmptyDetails() {
    return (
        <section className="mt-4 border-t border-border pt-4">
            <h2 className="text-sm">Compilation details</h2>
            <p className="mt-1 text-xs text-muted-foreground">
                Select a compilation event in the timeline to inspect its details.
            </p>
        </section>
    );
}

function EmptyState() {
    return (
        <div className={FRAME_CLASS}>
            <div
                className="flex min-h-32 w-full items-center justify-center px-3 py-4 text-center text-xs text-muted-foreground">
                No compilation attempts were recorded.
            </div>
        </div>
    );
}
