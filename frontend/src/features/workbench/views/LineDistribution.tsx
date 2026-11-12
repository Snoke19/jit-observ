import type {ParserInfo} from "@/lib/api";
import {cn} from 'cn';

const numberFormatter = new Intl.NumberFormat('en-US');

export function LineDistribution({info, total}: { info: ParserInfo; total: number }) {
    const categories = [
        {label: 'Header', value: info.headerLines, className: 'bg-chart-1'},
        {label: 'Class loader', value: info.classLoaderLines, className: 'bg-chart-2'},
        {label: 'Compilation', value: info.compilationLines, className: 'bg-chart-3'},
        {label: 'Assembly', value: info.assemblyLines, className: 'bg-chart-4'},
    ];

    return (
        <section className="rounded-lg bg-card">
            <div className="flex flex-wrap items-center justify-between gap-2">
                <h4 className="font-mono text-xs font-medium tracking-wider text-muted-foreground uppercase">
                    Classified line distribution
                </h4>
            </div>

            <div
                role="img"
                aria-label={categories
                    .map((category) => `${category.label}: ${formatNumber(category.value)} lines`)
                    .join(', ')}
                className="mt-3 flex h-3 overflow-hidden rounded-full bg-muted"
            >
                {categories.map((category) => {
                    const percentage =
                        total > 0
                            ? Math.max(0, Math.min((category.value / total) * 100, 100))
                            : 0;

                    return (
                        <span
                            key={category.label}
                            aria-hidden="true"
                            className={`${category.className} transition-[width]`}
                            style={{width: `${percentage}%`}}
                        />
                    );
                })}
            </div>

            <ul className="mt-3 flex flex-wrap gap-2">
                {categories.map((category) => (
                    <li key={category.label}
                        className="flex min-w-36 flex-1 items-center justify-between gap-3 rounded-md bg-muted/40 px-2.5 py-2">
            <span className="flex min-w-0 items-center gap-2 text-xs text-muted-foreground">
              <span
                  aria-hidden="true"
                  className={cn('size-2.5 shrink-0 rounded-full', category.className)}
              />
              <span className="truncate">{category.label}</span>
            </span>

                        <span className="shrink-0 text-right font-mono text-xs tabular-nums">
              <span className="font-medium text-foreground">
                {formatNumber(category.value)}
              </span>
              <span className="ml-1.5 text-muted-foreground">
                {total > 0 ? formatPercent(category.value, total) : '0%'}
              </span>
            </span>
                    </li>
                ))}
            </ul>
        </section>
    );
}

function formatNumber(value: number): string {
    return numberFormatter.format(value);
}

function formatPercent(value: number, total: number): string {
    if (total <= 0) {
        return '0.00%';
    }

    const percent = (value / total) * 100;
    return `${percent.toFixed(2)}%`;
}