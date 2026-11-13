import {formatNumber} from "@/lib/format.ts";

type ConfiguredLocationListProps = {
    label: string;
    locations: string[];
    emptyNote: string;
};

export function ConfiguredLocationList({label, locations, emptyNote}: ConfiguredLocationListProps) {
    const showList = locations.length > 0;

    return (
        <div className="min-w-0 rounded-lg bg-muted/35 p-3">
            <h4 className="flex flex-wrap items-center gap-1.5 font-mono text-xs font-semibold tracking-wider text-foreground uppercase">
                <span>{label}</span>
                {showList && (
                    <span
                        className="rounded-full bg-muted/60 px-1.5 py-0.5 text-[10px] font-semibold text-muted-foreground normal-case tabular-nums">
                        {formatNumber(locations.length)}
                    </span>
                )}
            </h4>

            {showList ? (
                <ul className="mt-1.5 flex max-h-80 flex-col gap-1 overflow-auto">
                    {locations.map((location, index) => (
                        <li key={`${index}-${location}`}
                            className="rounded-md bg-muted/40 px-2 py-1 font-mono text-xs leading-relaxed break-all text-foreground">
                            {location}
                        </li>
                    ))}
                </ul>
            ) : (
                <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
                    {emptyNote}
                </p>
            )}
        </div>
    );
}