import {type RefObject, useCallback, useEffect, useMemo, useRef, useState,} from 'react';
import type {ScaleLinear} from 'd3';
import {scaleLinear} from 'd3';

import {computeDomainMax, maxZoomForWidth,} from '@/features/workbench/methods/details/view/timeline/model/geometry.ts';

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

import {TimelineGrid} from './TimelineGrid.tsx';
import {TimelineRow} from './TimelineRow.tsx';
import {TimeRuler} from './TimeRuler.tsx';
import {ZoomControls} from './ZoomControls.tsx';

import {createCrosshairStore} from './crosshairStore.ts';
import {PlotCrosshair} from './Crosshair.tsx';

import {useContainerSize} from './hooks/useContainerSize.ts';
import {useCrosshairTracking} from './hooks/useCrosshairTracking.ts';
import {useRulerModel} from './hooks/useRulerModel.ts';
import {useScrollTracking} from './hooks/useScrollTracking.ts';
import {useWheelPanZoom} from './hooks/useWheelPanZoom.ts';
import {useZoomControl} from './hooks/useZoomControl.ts';

type TimelineViewportProps = {
    attempts: Attempt[];
    listRef: RefObject<HTMLDivElement | null>;
    frameRef: RefObject<HTMLDivElement | null>;
};

export function TimelineViewport({attempts, listRef, frameRef}: TimelineViewportProps) {
    const viewportRef = useRef<HTMLDivElement>(null);
    const scaleRef = useRef<ScaleLinear<number, number> | null>(null);

    const [containerRef, containerSize] = useContainerSize<HTMLDivElement>();

    const setViewportElement = useCallback((element: HTMLDivElement | null) => {
        containerRef.current = element;
        viewportRef.current = element;
    }, [containerRef]);

    const {zoom, handleZoom, resetZoom} = useZoomControl({
        viewportWidthForClamp: containerSize.width,
        viewportRef,
        scaleRef,
    });

    const maxZoom = maxZoomForWidth(containerSize.width, TIMELINE_SCALE.maxZoom, MAX_CONTENT_WIDTH_PX);

    const syncListPosition = useCallback(() => {
        const list = listRef.current;
        const viewport = viewportRef.current;

        if (list && viewport) {
            list.style.transform = `translateY(${-viewport.scrollTop}px)`;
        }
    }, [listRef]);

    useWheelPanZoom({frameRef, viewportRef, onZoom: handleZoom});

    const {scrollLeft, handleScroll} = useScrollTracking({viewportRef, onScroll: syncListPosition});
    const [crosshairStore] = useState(createCrosshairStore);

    const effectiveDomainMax = useMemo(
        () => computeDomainMax(attempts.map(({entry}) => entry)),
        [attempts],
    );

    const baseWidth = containerSize.width > 0 ? containerSize.width : 1;
    const contentWidth = Math.min(MAX_CONTENT_WIDTH_PX, Math.floor(baseWidth * zoom));
    const rowsHeight = attempts.length * ROW_HEIGHT_PX;
    const availableRowsHeight = Math.max(0, containerSize.height - RULER_HEIGHT_PX,);
    const contentHeight = Math.max(rowsHeight, availableRowsHeight,);

    const scale = useMemo(
        () => scaleLinear()
            .domain([0, effectiveDomainMax])
            .range(
                effectiveDomainMax > 0
                    ? [0, Math.max(1, contentWidth - PLOT_PADDING_RIGHT_PX)]
                    : [0, 0],
            ),
        [effectiveDomainMax, contentWidth],
    );

    useEffect(() => {
        scaleRef.current = scale;
    }, [scale]);

    useEffect(() => {
        syncListPosition();
    }, [attempts, syncListPosition]);

    const tickPadPx = Math.max(TICK_PAD_PX, Math.round(containerSize.width * TICK_PAD_VIEWPORT_FRACTION));

    const {rulerTicks, formatTick, formatMinorTick, labelMinors, gridMinorTicks,} = useRulerModel({
        scale,
        scrollLeft,
        viewportWidth: containerSize.width,
        contentWidth,
        tickPadPx,
    });

    useCrosshairTracking({
        store: crosshairStore,
        viewportRef,
    });

    useEffect(() => {
        crosshairStore.set(null);
    }, [crosshairStore, scale]);

    const zoomOut = useCallback(
        () => handleZoom(1 / TIMELINE_SCALE.zoomStepFactor),
        [handleZoom],
    );

    const zoomIn = useCallback(
        () => handleZoom(TIMELINE_SCALE.zoomStepFactor),
        [handleZoom],
    );

    return (
        <>
            <div className="absolute right-0 top-0">
                <ZoomControls
                    zoom={zoom}
                    canZoomOut={zoom > TIMELINE_SCALE.minZoom}
                    canZoomIn={zoom < maxZoom}
                    onZoomOut={zoomOut}
                    onZoomIn={zoomIn}
                    onReset={resetZoom}
                />
            </div>

            <div
                ref={setViewportElement}
                role="region"
                aria-label="Compilation timeline track"
                tabIndex={0}
                className="min-w-0 flex-1 overflow-auto overscroll-contain focus-visible:outline-none
                focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring"
                onScroll={handleScroll}
            >
                <div style={{width: contentWidth}}>
                    <TimeRuler
                        model={rulerTicks}
                        scale={scale}
                        formatTick={formatTick}
                        formatMinorTick={formatMinorTick}
                        labelMinors={labelMinors}
                        scrollLeft={scrollLeft}
                        viewportWidth={containerSize.width || contentWidth}
                        crosshairStore={crosshairStore}
                    />

                    <div
                        className="relative"
                        style={{height: contentHeight}}
                    >
                        <TimelineGrid
                            majorTicks={rulerTicks.majors}
                            minorTicks={gridMinorTicks}
                            timeScale={scale}
                        />

                        {attempts.map(({key, entry}) => (
                            <TimelineRow
                                key={key}
                                compilation={entry}
                                timeScale={scale}
                                timelineWidthPx={contentWidth}
                            />
                        ))}

                        <PlotCrosshair store={crosshairStore}/>
                    </div>
                </div>
            </div>
        </>
    );
}