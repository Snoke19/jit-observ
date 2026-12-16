import type {ScaleLinear} from 'd3';
import {memo} from 'react';
import {cn} from "cn";

type TimelineGridLinesProps = {
    majorTicks: number[];
    minorTicks: number[];
    timeScale: ScaleLinear<number, number>;
};

export const TimelineGrid = memo(
    function TimelineGrid({majorTicks, minorTicks, timeScale}: TimelineGridLinesProps) {
        return (
            <div className="pointer-events-none absolute inset-0 overflow-hidden">
                {minorTicks.map(tick => (
                    <TimelineGridLine key={`minor-${tick}`} tick={tick} timeScale={timeScale} variant="minor"/>
                ))}

                {majorTicks.map(tick => (
                    <TimelineGridLine key={`major-${tick}`} tick={tick} timeScale={timeScale} variant="major"/>
                ))}
            </div>
        );
    }
);

type TimelineGridLineProps = {
    tick: number;
    timeScale: ScaleLinear<number, number>;
    variant: 'major' | 'minor';
};

const TimelineGridLine = memo(
    function TimelineGridLine({tick, timeScale, variant}: TimelineGridLineProps) {
        const position = timeScale(tick);

        if (!Number.isFinite(position)) return null;

        const className = variant === 'minor' ? 'bg-border/15' : tick === 0 ? 'bg-border' : 'bg-border/40';

        return <div className={cn('absolute inset-y-0 w-px', className)} style={{left: position}}/>;
    }
);