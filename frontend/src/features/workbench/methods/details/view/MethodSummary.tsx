import type {CompiledMethodInfo} from '@/lib/api/types.ts';

type MethodSummaryProps = {
    method: CompiledMethodInfo;
};

function signature(method: CompiledMethodInfo): string {
    return `${method.signature ? `${method.signature}.` : ''}${method.methodName}(${method.paramTypeNames?.join(', ') ?? ''})`;
}

export function MethodSummary({method}: MethodSummaryProps) {
    return (
        <section className="rounded-lg bg-card p-4 text-card-foreground">
            <div className="flex flex-wrap items-start justify-between gap-4">
                <div className="min-w-0">
                    <h1 className="text-xl font-semibold">Method Details</h1>
                    <p className="mt-1 break-all font-mono text-sm text-muted-foreground">{signature(method)}</p>
                </div>
            </div>
        </section>
    );
}
