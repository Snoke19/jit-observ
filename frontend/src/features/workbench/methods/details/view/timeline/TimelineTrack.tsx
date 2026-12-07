import {memo, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import type {ScaleLinear} from 'd3';
import {scaleLinear} from 'd3';
import {computeDomainMax} from '@/features/workbench/methods/details/view/timeline/model/geometry.ts';
import type {Attempt} from './model/types.ts';
import {
    MAX_CONTENT_WIDTH_PX,
    PLOT_PADDING_RIGHT_PX,
    ROW_HEIGHT_PX,
    RULER_HEIGHT_PX,
    TICK_PAD_PX,
    TICK_PAD_VIEWPORT_FRACTION,
    TIMELINE_SCALE,
} from './model/constants.ts';
import {CompilationDetails} from '../CompilationDetails.tsx';
import {AttemptRows} from './AttemptRows.tsx';
import {TimelineGrid} from './TimelineGrid.tsx';
import {TimelineRow} from './TimelineRow.tsx';
import {ZoomControls} from './ZoomControls.tsx';
import {useContainerSize} from './hooks/useContainerSize.ts';
import {useScrollTracking} from './hooks/useScrollTracking.ts';
import {useWheelPanZoom} from './hooks/useWheelPanZoom.ts';
import {useZoomControl} from './hooks/useZoomControl.ts';
import {TimeRuler, useRulerModel} from './ruler/index.ts';

const FRAME_CLASS = 'mt-3 flex max-h-96 overflow-hidden rounded-[10px] border border-border';

const SCROLLER_CLASS = 'min-w-0 flex-1 overflow-auto overscroll-contain focus-visible:outline-none '
    + 'focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring '
    + '[scrollbar-width:thin] [scrollbar-color:var(--border)_transparent] '
    + '[&::-webkit-scrollbar]:h-2 [&::-webkit-scrollbar]:w-2 [&::-webkit-scrollbar-track]:bg-transparent '
    + '[&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-border '
    + '[&::-webkit-scrollbar-thumb:hover]:bg-muted-foreground/40 [&::-webkit-scrollbar-corner]:bg-transparent';

const PHASE_LEGEND = [
    {label: 'Queue wait', swatch: 'bg-warning/45'},
    {label: 'Compiling', swatch: 'bg-chart-1'},
    {label: 'Stale', swatch: 'bg-muted-foreground/45'},
    {label: 'Failed', swatch: 'bg-destructive/70'},
];

type TimelineTrackProps = {
    attempts: Attempt[];
};

export const TimelineTrack = memo(function TimelineTrack({attempts}: TimelineTrackProps) {
    const frameRef = useRef<HTMLDivElement>(null);
    const listRef = useRef<HTMLDivElement>(null);
    const scaleRef = useRef<ScaleLinear<number, number> | null>(null);
    const [viewportRef, containerSize] = useContainerSize<HTMLDivElement>();
    const [selectedAttemptKey, setSelectedAttemptKey] = useState<string | null>(() => attempts[0]?.key ?? null);

    const handleSelect = useCallback((key: string) => setSelectedAttemptKey(key), []);
    const selectedAttempt = attempts.find(attempt => attempt.key === selectedAttemptKey) ?? attempts[0] ?? null;

    const {zoom, maxZoom, handleZoom, resetZoom, restoreZoomAnchor} = useZoomControl({
        viewportWidthForClamp: containerSize.width,
        viewportRef,
        scaleRef,
    });

    useWheelPanZoom({frameRef, viewportRef, onZoom: handleZoom});

    const syncListPosition = useCallback(() => {
        const list = listRef.current;
        const viewport = viewportRef.current;
        if (list && viewport) list.style.transform = `translateY(${-viewport.scrollTop}px)`;
    }, [listRef, viewportRef]);

    const {scrollLeft, handleScroll} = useScrollTracking({viewportRef, onScroll: syncListPosition});

    const effectiveDomainMax = useMemo(
        () => computeDomainMax(attempts.map(({entry}) => entry)),
        [attempts],
    );

    const contentWidth = Math.min(MAX_CONTENT_WIDTH_PX, Math.floor((containerSize.width || 1) * zoom));
    const contentHeight = Math.max(
        attempts.length * ROW_HEIGHT_PX,
        containerSize.height - RULER_HEIGHT_PX,
    );
    const viewportWidth = containerSize.width || contentWidth;

    const scale = useMemo(
        () => scaleLinear()
            .domain([0, effectiveDomainMax])
            .range([0, effectiveDomainMax > 0 ? Math.max(1, contentWidth - PLOT_PADDING_RIGHT_PX) : 0]),
        [effectiveDomainMax, contentWidth],
    );

    useEffect(() => {
        scaleRef.current = scale;
        restoreZoomAnchor();
    }, [scale, restoreZoomAnchor]);

    useEffect(() => {
        syncListPosition();
    }, [attempts, syncListPosition]);

    const {rulerTicks, gridMinorTicks} = useRulerModel({
        scale,
        scrollLeft,
        viewportWidth,
        contentWidth,
        tickPadPx: Math.max(TICK_PAD_PX, Math.round(containerSize.width * TICK_PAD_VIEWPORT_FRACTION)),
        targetPixelsPerTick: TIMELINE_SCALE.targetPixelsPerTick,
        minTickCount: TIMELINE_SCALE.minTickCount,
        maxTickCount: TIMELINE_SCALE.maxTickCount,
    });

    const zoomOut = useCallback(() => handleZoom(1 / TIMELINE_SCALE.zoomStepFactor), [handleZoom]);
    const zoomIn = useCallback(() => handleZoom(TIMELINE_SCALE.zoomStepFactor), [handleZoom]);

    return (
        <div>
            <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
                <h2 className="font-semibold">Method compilation timeline</h2>
                <div className="flex items-center gap-4">
                    <PhaseLegend/>
                    <ZoomControls
                        zoom={zoom}
                        canZoomOut={zoom > TIMELINE_SCALE.minZoom}
                        canZoomIn={zoom < maxZoom}
                        onZoomOut={zoomOut}
                        onZoomIn={zoomIn}
                        onReset={resetZoom}
                    />
                </div>
            </div>

            {attempts.length === 0 ? <EmptyState/> : (
                <div ref={frameRef} className={FRAME_CLASS}>
                    <AttemptRows
                        attempts={attempts}
                        listRef={listRef}
                        selectedAttemptKey={selectedAttempt?.key ?? null}
                        onSelect={handleSelect}
                    />

                    <div
                        ref={viewportRef}
                        role="region"
                        tabIndex={0}
                        className={SCROLLER_CLASS}
                        onScroll={handleScroll}
                    >
                        <div style={{width: contentWidth}}>
                            <TimeRuler model={rulerTicks}
                                       scale={scale}
                                       scrollLeft={scrollLeft}
                                       viewportWidth={viewportWidth}
                                       heightPx={RULER_HEIGHT_PX}/>

                            <div className="relative" style={{height: contentHeight}}>
                                <TimelineGrid majorTicks={rulerTicks.majors} minorTicks={gridMinorTicks}
                                              timeScale={scale}/>

                                {attempts.map(({key, entry}) => (
                                    <TimelineRow
                                        key={key}
                                        attemptKey={key}
                                        compilation={entry}
                                        selected={key === selectedAttempt?.key}
                                        onSelect={handleSelect}
                                        timeScale={scale}
                                        timelineWidthPx={contentWidth}
                                    />
                                ))}
                            </div>
                        </div>
                    </div>
                </div>
            )}

            {selectedAttempt
                ? <CompilationDetails compilation={selectedAttempt.entry}/>
                : <EmptyDetails/>}
        </div>
    );
});

function PhaseLegend() {
    return (
        <ul className="hidden items-center gap-3 md:flex">
            {PHASE_LEGEND.map(({label, swatch}) => (
                <li key={label} className="flex items-center gap-1.5 text-[11px] text-muted-foreground">
                    <i className={`h-1.5 w-3 rounded-sm ${swatch}`}/>
                    {label}
                </li>
            ))}
        </ul>
    );
}

function EmptyDetails() {
    return (
        <section className="mt-4 border-t border-border pt-4">
            <h2 className="text-[14.5px] font-semibold tracking-tight">Compilation details</h2>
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