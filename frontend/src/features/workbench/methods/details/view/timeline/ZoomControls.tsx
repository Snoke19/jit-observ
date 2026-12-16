import {memo} from 'react';
import {cn} from 'cn';

const SEGMENT_CLASS = 'flex h-7 items-center justify-center text-muted-foreground transition-colors select-none '
    + 'hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 '
    + 'focus-visible:ring-inset focus-visible:ring-ring disabled:pointer-events-none disabled:opacity-40';

type ZoomControlsProps = {
    zoom: number;
    canZoomOut: boolean;
    canZoomIn: boolean;
    onZoomOut: () => void;
    onZoomIn: () => void;
    onReset: () => void;
};

export const ZoomControls = memo(
    function ZoomControls({zoom, canZoomOut, canZoomIn, onZoomOut, onZoomIn, onReset}: ZoomControlsProps) {
        const percent = Math.round(zoom * 1000) / 10;

        return (
            <div role="group" aria-label="Zoom controls"
                 className="flex items-stretch overflow-hidden rounded-md border border-border bg-background shadow-sm">
                <button type="button"
                        aria-label="Zoom out"
                        title="Zoom out (Ctrl+scroll)"
                        disabled={!canZoomOut}
                        onClick={onZoomOut}
                        className={cn(SEGMENT_CLASS, 'w-7 border-r border-border text-sm leading-none')}
                >
                    −
                </button>
                <button type="button"
                        aria-label="Reset zoom to 100%"
                        title="Reset zoom to 100%"
                        disabled={percent === 100}
                        onClick={onReset}
                        className={cn(SEGMENT_CLASS, 'w-16 text-[11px] tabular-nums')}
                >
                    {percent}%
                </button>
                <button type="button"
                        aria-label="Zoom in"
                        title="Zoom in (Ctrl+scroll)"
                        disabled={!canZoomIn}
                        onClick={onZoomIn}
                        className={cn(SEGMENT_CLASS, 'w-7 border-l border-border text-sm leading-none')}
                >
                    +
                </button>
            </div>
        );
    }
);