import type {ScaleLinear} from 'd3';
import {cn} from 'cn';
import {memo} from 'react';
import type {CrosshairStore} from './crosshairStore.ts';

const LABEL_EDGE_THRESHOLD_PX = 40;

type FormatCrosshairProp = {
    scale: ScaleLinear<number, number>,
    factor: number,
    suffix: string,
    contentX: number,
}

function formatCrosshair({scale, factor, suffix, contentX}: FormatCrosshairProp): string {
    const unitsPerPixel = Math.abs(scale.invert(1) - scale.invert(0)) * factor;

    const decimals = Number.isFinite(unitsPerPixel) && unitsPerPixel > 0 ?
        Math.min(100, Math.ceil(-Math.log10(unitsPerPixel))) : 0;

    const value = scale.invert(contentX) * factor;
    return Number.isFinite(value) ? `${value.toFixed(decimals)} ${suffix}` : '—';
}

export const PlotCrosshair = memo(
    function PlotCrosshair({store}: { store: CrosshairStore }) {
        const x = store.useCrosshair();
        if (x === null) return null;

        return (
            <div data-crosshair="plot" className="pointer-events-none absolute inset-y-0 z-10 w-px bg-foreground/40"
                 style={{left: x}}/>
        );
    }
);

type RulerCrosshairReturn = {
    store: CrosshairStore;
    scale: ScaleLinear<number, number>;
    factor: number;
    suffix: string;
    scrollLeft: number;
    viewportWidth: number;
}

export const RulerCrosshair = memo(
    function RulerCrosshair({store, scale, factor, suffix, scrollLeft, viewportWidth}: RulerCrosshairReturn) {

        const x = store.useCrosshair();
        if (x === null) return null;
        const labelAlignment = x - scrollLeft < LABEL_EDGE_THRESHOLD_PX
            ? ''
            : scrollLeft + viewportWidth - x < LABEL_EDGE_THRESHOLD_PX ? '-translate-x-full' : '-translate-x-1/2';

        return (
            <>
                <div data-crosshair="ruler" className="pointer-events-none absolute inset-y-0 w-px bg-foreground/50"
                     style={{left: x}}/>
                <div className={cn('pointer-events-none absolute top-0.5 z-20', labelAlignment)} style={{left: x}}>
                    <span data-crosshair="label"
                          className="block whitespace-nowrap rounded-sm bg-foreground px-1 py-px text-[9px] font-medium tabular-nums text-background">
                        {formatCrosshair({scale, factor, suffix, contentX: x})}
                    </span>
                </div>
            </>
        );
    }
);
