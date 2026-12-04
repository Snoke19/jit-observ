import type {ScaleLinear} from 'd3';
import {cn} from 'cn';

type TimelineGridLineProps = {
    tick: number;
    timeScale: ScaleLinear<number, number>;
    variant: 'major' | 'minor';
};

export function TimelineGridLine({tick, timeScale, variant}: TimelineGridLineProps) {
    const position = timeScale(tick);

    if (!Number.isFinite(position)) return null;

    const className = variant === 'minor' ? 'bg-border/15' : tick === 0 ? 'bg-border' : 'bg-border/40';

    return <div className={cn('absolute inset-y-0 w-px', className)} style={{left: position}}/>;
}