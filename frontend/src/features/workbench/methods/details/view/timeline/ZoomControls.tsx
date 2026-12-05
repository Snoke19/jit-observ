import {cn} from 'cn';
import {memo} from 'react';

const ZOOM_BUTTON_CLASS = 'flex h-6 items-center justify-center rounded-md border border-border '
    + 'bg-background text-sm leading-none text-muted-foreground transition-colors select-none '
    + 'hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 '
    + 'focus-visible:ring-ring disabled:pointer-events-none disabled:opacity-40';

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
        return (
            <div role="group" aria-label="Zoom controls" className="flex items-center gap-1">
                <button type="button"
                        aria-label="Zoom out"
                        title="Zoom out (Ctrl+scroll)"
                        disabled={!canZoomOut}
                        onClick={onZoomOut}
                        className={cn(ZOOM_BUTTON_CLASS, 'w-6')}
                >
                    -
                </button>
                <button type="button"
                        aria-label="Reset zoom to 100%"
                        title="Reset zoom to 100%"
                        disabled={!canZoomOut}
                        onClick={onReset}
                        className={cn(ZOOM_BUTTON_CLASS, 'w-14 text-[11px] tabular-nums')}
                >
                    {Math.round(zoom * 1000) / 10}%
                </button>
                <button type="button"
                        aria-label="Zoom in"
                        title="Zoom in (Ctrl+scroll)"
                        disabled={!canZoomIn}
                        onClick={onZoomIn}
                        className={cn(ZOOM_BUTTON_CLASS, 'w-6')}
                >
                    +
                </button>
            </div>
        );
    }
);
