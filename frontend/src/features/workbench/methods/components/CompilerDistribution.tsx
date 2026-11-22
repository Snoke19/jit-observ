import type {CompilerCompilationCount} from '@/lib/api/types.ts';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip.tsx';
import {classificationEvent} from '@/lib/compiler-colors.ts';
import {COMPILER_LABELS} from '@/lib/api/types/compiler.ts';
import {COMPILATION_KIND_LABELS} from '@/lib/api/types/compilationKind.ts';
import * as React from "react";

type CompilerDistributionProps = {
    compilerCounts: readonly CompilerCompilationCount[];
};

type CompilerSegmentProps = {
    entry: CompilerCompilationCount;
    showLabel: boolean;
};

function getHoverExpandRem(segmentCount: number): number {
    const t = Math.min(1, Math.max(0, (segmentCount - 5) / 25));
    return 1 + t * 5;
}

export function CompilerDistribution({compilerCounts}: CompilerDistributionProps) {
    const compilerCountsTotal = compilerCounts.length;
    const showLabels = compilerCountsTotal <= 5;
    const hoverExpandRem = getHoverExpandRem(compilerCountsTotal);

    return (
        <div className="flex h-8 items-center gap-2">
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
                    style={{'--hover-expand': `${hoverExpandRem}rem`} as React.CSSProperties}
                >
                    {compilerCounts.map((entry, index) => (
                        <CompilerSegment
                            key={`${index}-${entry.compiler}-${entry.compilationKind}`}
                            entry={entry}
                            showLabel={showLabels}
                        />
                    ))}
                </div>
            </div>
        </div>
    );
}

function CompilerSegment({entry, showLabel}: CompilerSegmentProps) {
    const {compiler, compilationKind} = entry;
    const event = classificationEvent(compiler, compilationKind);
    const compilerLabel = compiler === null ? '' : COMPILER_LABELS[compiler];
    const kindLabel = compilationKind === null ? '' : COMPILATION_KIND_LABELS[compilationKind];
    const label = [compilerLabel, kindLabel].filter(Boolean).join(' ') || 'N/A';

    const segment = (
        <div className={`flex h-full min-w-0 flex-1 items-center justify-center overflow-hidden ${event.className}`}>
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