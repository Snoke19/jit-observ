import type {CompilerCompilationCount} from '@/lib/api/types.ts';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip.tsx';
import {COMPILER_COLORS, COMPILER_LABELS} from '@/lib/api/types/compiler.ts';
import {COMPILATION_KIND_LABELS, CompilationKind} from '@/lib/api/types/compilationKind.ts';

type CompilerDistributionProps = {
    compilerCounts: readonly CompilerCompilationCount[];
};

type CompilerSegmentProps = {
    entry: CompilerCompilationCount;
    showLabel: boolean;
}

export function CompilerDistribution({compilerCounts}: CompilerDistributionProps) {
    const compilerCountsTotal = compilerCounts.length;
    const showLabels = compilerCountsTotal <= 5;

    return (
        <div className="flex h-8 items-center gap-2">
            <span className="font-mono text-xs tabular-nums text-muted-foreground">
                {compilerCountsTotal}
            </span>

            <div className="relative h-8 flex-1">
                <div className="group absolute inset-y-0 inset-x-0 flex items-center transition-all duration-300
                ease-out hover:-inset-x-24 hover:z-50">
                    <div className="flex h-1.5 w-full divide-x divide-black/30 overflow-hidden rounded-full
                    bg-muted/50 shadow-sm ring-1 ring-inset ring-black/5 transition-all duration-300 ease-out
                    group-hover:h-6 group-hover:shadow-xl group-hover:shadow-black/25 group-hover:ring-black/10">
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
        </div>
    );
}

function CompilerSegment({entry, showLabel}: CompilerSegmentProps) {
    const {compiler, compilationKind} = entry;
    const color = compiler === null ? 'bg-muted-foreground' : COMPILER_COLORS[compiler];
    const compilerLabel = compiler === null ? '' : COMPILER_LABELS[compiler];
    const label = compilationKind === null || compilationKind === CompilationKind.UNKNOWN
        ? compilerLabel : `${compilerLabel} ${COMPILATION_KIND_LABELS[compilationKind]}`;

    const segment = (
        <div
            className={`group/segment flex h-full min-w-0 flex-1 items-center justify-center overflow-hidden ${color}`}>
            {showLabel && (
                <span className="min-w-0 whitespace-normal text-center rounded px-1.5 py-0.5 text-[10px] font-semibold
                leading-tight text-white opacity-0 scale-90 transition-all duration-200 group-hover:text-xs
                group-hover:scale-100 group-hover:opacity-100">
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