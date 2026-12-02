import type {CSSProperties} from 'react';
import type {CompilerCompilationCount} from '@/lib/api/types.ts';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip.tsx';
import {classificationEvent} from '@/lib/compiler-colors.ts';

type CompilerDistributionProps = {
    compilerCounts: readonly CompilerCompilationCount[];
};

type CompilerSegmentProps = {
    entry: CompilerCompilationCount;
    showLabel: boolean;
};

function getHoverExpandRem(segmentCount: number): number {
    const t = Math.min(1, Math.max(0, (segmentCount - 5) / 25));
    return 3 + t * 10;
}

export function CompilerDistribution({compilerCounts}: CompilerDistributionProps) {
    const compilerCountsTotal = compilerCounts.length;
    const showLabels = compilerCountsTotal <= 5;
    const hoverExpandRem = getHoverExpandRem(compilerCountsTotal);
    const occurrences = new Map<string, number>();

    return (
        <div className="flex h-8 min-w-44 items-center gap-2">
            <span className="font-mono text-xs tabular-nums text-muted-foreground">
                {compilerCountsTotal} →
            </span>

            <div className="relative h-8 flex-1">
                <div
                    className="group absolute left-0 right-0 top-1/2 flex h-2.5 -translate-y-1/2
                    items-center divide-x divide-black/30 overflow-hidden rounded-full bg-muted/50
                    shadow-sm ring-1 ring-inset ring-black/5
                    transition-[left,right,height,box-shadow] duration-200 ease-out
                    hover:z-50 hover:h-6 hover:shadow-xl hover:shadow-black/25 hover:ring-black/10
                    hover:-left-(--hover-expand) hover:-right-(--hover-expand)"
                    style={{'--hover-expand': `${hoverExpandRem}rem`} as CSSProperties}
                >
                    {compilerCounts.map(entry => {
                        const identity = JSON.stringify([entry.compiler, entry.compilationKind]);
                        const occurrence = occurrences.get(identity) ?? 0;
                        occurrences.set(identity, occurrence + 1);
                        return (
                            <CompilerSegment
                                key={`${identity}-${occurrence}`}
                                entry={entry}
                                showLabel={showLabels}
                            />
                        );
                    })}
                </div>
            </div>
        </div>
    );
}

function CompilerSegment({entry, showLabel}: CompilerSegmentProps) {
    const {compiler, compilationKind} = entry;
    const {className, label} = classificationEvent(compiler, compilationKind);

    const segment = (
        <div className={`flex h-full min-w-0 flex-1 items-center justify-center overflow-hidden ${className}`}>
            {showLabel && (
                <span className="pointer-events-none min-w-0 whitespace-nowrap rounded px-1.5 py-0.5 text-center
                text-[10px] font-semibold leading-tight bg-background/85 text-foreground opacity-0 scale-90
                transition-[opacity,transform] duration-150 group-hover:scale-100 group-hover:opacity-100">
                    {label}
                </span>
            )}
        </div>
    );

    if (showLabel) return segment;

    return (
        <Tooltip>
            <TooltipTrigger render={segment}/>
            <TooltipContent>{label}</TooltipContent>
        </Tooltip>
    );
}