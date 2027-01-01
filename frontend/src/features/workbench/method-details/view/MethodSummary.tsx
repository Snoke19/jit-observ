import type {CompiledMethodInfo, MethodBytecodeMetrics} from '@/lib/api/types.ts';
import {formatDeclaration} from '@/lib/format.ts';

type MethodSummaryProps = {
    method: CompiledMethodInfo;
    bytecodeMetrics: MethodBytecodeMetrics;
};

type Metric = {
    label: string;
    value: number;
    suffix?: string;
};

function buildMetrics(metrics: MethodBytecodeMetrics): Metric[] {
    const candidates: Array<{ label: string; value: number | null; suffix?: string }> = [
        {label: 'Bytecode Size', value: metrics.sizeBytes, suffix: ' B'},
        {label: 'Bytecode Instructions', value: metrics.instructionCount},
        {label: 'Exception Handlers', value: metrics.exceptionHandlerCount},
    ];

    return candidates.filter((metric): metric is Metric => metric.value !== null);
}

function MetricCard({label, value, suffix}: Metric) {
    return (
        <div>
            <dt className="text-xs text-muted-foreground">{label}</dt>
            <dd className="mt-1 font-mono text-lg font-semibold">
                {value.toLocaleString()}{suffix ?? ''}
            </dd>
        </div>
    );
}

export function MethodSummary({method, bytecodeMetrics}: MethodSummaryProps) {
    const metrics = buildMetrics(bytecodeMetrics);

    return (
        <section className="rounded-lg bg-card p-4 text-card-foreground">
            <div>
                <h1 className="text-xl font-semibold">Method Details</h1>
                <p className="mt-1 break-all font-mono text-sm text-muted-foreground">
                    {method.signature}
                </p>
                <p className="mt-2 break-all font-mono text-sm font-medium">
                    {formatDeclaration({...method, isConstructor: method.constructor})}
                </p>
            </div>

            {metrics.length > 0 && (
                <div className="mt-5 border-t pt-4">
                    <h2 className="text-sm font-medium">Bytecode Statistics</h2>
                    <dl className="mt-3 grid grid-cols-2 gap-4 sm:grid-cols-3">
                        {metrics.map(metric => <MetricCard key={metric.label} {...metric}/>)}
                    </dl>
                </div>
            )}
        </section>
    );
}