import type {ScaleLinear} from 'd3';
import {TimelineGridLine} from './TimelineGridLine';

type TimelineGridLinesProps = {
    majorTicks: number[];
    minorTicks: number[];
    timeScale: ScaleLinear<number, number>;
};

export function TimelineGridLines({majorTicks, minorTicks, timeScale}: TimelineGridLinesProps) {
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