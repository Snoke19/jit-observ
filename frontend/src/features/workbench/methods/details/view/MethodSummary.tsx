import type {CompiledMethodInfo} from '@/lib/api/types.ts';

type MethodSummaryProps = {
    method: CompiledMethodInfo;
};

type MetricProps = {
    label: string;
    value: number | null;
    suffix?: string;
};

function formatDeclaration(method: CompiledMethodInfo): string {
    const parameters = method.paramTypeNames?.join(', ') ?? '';
    const returnType = method.constructor ? null : method.returnTypeName;

    return [method.modifiers, returnType, `${method.methodName}(${parameters})`].filter(Boolean).join(' ');
}

function Metric({label, value, suffix}: MetricProps) {
    if (value === null) return null;

    return (
        <div>
            <p className="text-xs text-muted-foreground">{label}</p>
            <p className="mt-1 font-mono text-lg font-semibold">
                {value.toLocaleString()}{suffix ?? ''}
            </p>
        </div>
    );
}

export function MethodSummary({method}: MethodSummaryProps) {
    const bytecodeMetrics: MetricProps[] = [
        {label: 'Bytecode Size', value: method.bytecodeSizeBytes, suffix: ' B'},
        {label: 'Bytecode Instructions', value: method.bytecodeInstructionCount},
        {label: 'Exception Handlers', value: method.exceptionHandlerCount},
    ].filter((metric) => metric.value !== null);

    return (
        <section className="rounded-lg bg-card p-4 text-card-foreground">
            <div>
                <h1 className="text-xl font-semibold">Method Details</h1>
                <p className="mt-1 break-all font-mono text-sm text-muted-foreground">
                    {method.signature}
                </p>
                <p className="mt-2 break-all font-mono text-sm font-medium">
                    {formatDeclaration(method)}
                </p>
            </div>
            {bytecodeMetrics.length > 0 && (
                <div className="mt-5 border-t pt-4">
                    <h2 className="text-sm font-medium">Bytecode Statistics</h2>
                    <div className="mt-3 grid grid-cols-2 gap-4 sm:grid-cols-3">
                        {bytecodeMetrics.map((metric) => <Metric key={metric.label} {...metric}/>)}
                    </div>
                </div>
            )}
        </section>
    );
}
