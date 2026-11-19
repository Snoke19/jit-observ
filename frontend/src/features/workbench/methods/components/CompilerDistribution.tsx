import {COMPILER_COLORS} from "../method-summary.ts";
import {Compiler} from "@/lib/api/types.ts";

type CompilerDistributionProps = {
    compilerCounts: Partial<Record<Compiler, number>>;
};

export function CompilerDistribution({compilerCounts}: CompilerDistributionProps) {
    const total = Object.values(Compiler).reduce(
        (sum, compiler) => sum + (compilerCounts[compiler] ?? 0),
        0,
    );

    const tooltip = Object.values(Compiler)
        .map(compiler => `${compiler}: ${compilerCounts[compiler] ?? 0}`)
        .join(' · ');

    return (
        <div className="flex items-center gap-2" title={tooltip}>
            <span className="font-mono text-xs text-muted-foreground">
                {total}
            </span>

            <div className="flex h-1.5 flex-1 overflow-hidden rounded-full bg-muted/50">
                {total > 0 && Object.values(Compiler).map(compiler => {
                    const count = compilerCounts[compiler] ?? 0;
                    if (count === 0) return null;

                    return (
                        <span
                            key={compiler}
                            className={COMPILER_COLORS[compiler]}
                            style={{width: `${(count / total) * 100}%`}}
                        />
                    );
                })}
            </div>
        </div>
    );
}