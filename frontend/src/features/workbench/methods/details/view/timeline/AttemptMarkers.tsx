import type {Attempt} from "@/features/workbench/methods/details/view/timeline/types.ts";
import type {ScaleLinear} from "d3";
import {validSeconds} from "@/features/workbench/methods/details/hooks/intervalGeometry.ts";
import {cn} from "cn";

type AttemptMarkersProps = {
    attempts: Attempt[];
    scale: ScaleLinear<number, number>;
};

/**
 * One thin vertical line per attempt, spanning the whole track, so attempts
 * stay locatable at deep zoom even when their bars are far off-screen.
 * Chart color = has a compile start; warning color = queued only.
 */
export function AttemptMarkers({attempts, scale}: AttemptMarkersProps) {
    return (
        <div className="pointer-events-none absolute inset-0 overflow-hidden">
            {attempts.map(({key, entry}) => {
                const start = validSeconds(entry.compileStartSeconds);
                const time = start ?? validSeconds(entry.queuedSeconds);
                if (time === null) return null;
                return (
                    <div
                        key={key}
                        className={cn('absolute inset-y-0 w-px', start !== null ? 'bg-chart-1/35' : 'bg-warning/35')}
                        style={{left: scale(time)}}
                    />
                );
            })}
        </div>
    );
}