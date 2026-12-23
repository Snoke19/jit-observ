import type {ReactNode} from "react";
import {ClassLocationsExplorer} from "@/features/workbench/overview/views/ClassLocationsExplorer.tsx";
import {formatNumber} from "@/lib/format.ts";
import {ReportSection} from "../components/ReportSection";
import type {ParserInfoProps} from "@/features/workbench/overview/components/types.ts";

export function ClassesLocations({info}: ParserInfoProps) {
    const applicationPackage =
        info.mainClass && info.mainClass.lastIndexOf('.') >= 0 ?
            info.mainClass.slice(0, info.mainClass.lastIndexOf('.')) : null;

    return (
        <ReportSection
            title="Classes and locations"
            description="Logged locations are derived from the log and may refer to paths on the machine that
                produced it. Configured class/source locations are server-side paths used for analysis; empty
                source locations only mean source lookup was not configured. Model classes are class names, not
                filesystem locations."
        >
            <div className="grid items-start gap-4 xl:grid-cols-2">
                <div className="flex min-w-0 flex-col gap-2">
                    <ClassLocationsExplorer title="Model classes"
                                            locations={info.modelClasses}
                                            applicationPackage={applicationPackage}/>
                    {info.modelClasses.length === 0 && (
                        <EmptyListNote>
                            No classes were registered in the parser model.
                        </EmptyListNote>
                    )}
                </div>
                <div className="flex min-w-0 flex-col gap-2">
                    <ClassLocationsExplorer title="Logged class locations"
                                            locations={info.loggedClassLocations}
                                            applicationPackage={applicationPackage}/>
                    {info.loggedClassLocations.length === 0 && (
                        <EmptyListNote>
                            No class locations were parsed from the log.
                        </EmptyListNote>
                    )}
                </div>
            </div>
            <div className="grid items-start gap-4 xl:grid-cols-2">
                <ConfiguredLocationList
                    label="Configured class locations"
                    locations={info.configuredClassLocations}
                    emptyNote="No class locations were configured for this parse — application classes may not have been resolved."
                />
                <ConfiguredLocationList
                    label="Configured source locations"
                    locations={info.configuredSourceLocations}
                    emptyNote="No source locations were configured — source viewing is simply unavailable, which is not a parse failure."
                />
            </div>
        </ReportSection>
    )
}

type ConfiguredLocationListProps = {
    label: string;
    locations: string[];
    emptyNote: string;
};

function ConfiguredLocationList({label, locations, emptyNote}: ConfiguredLocationListProps) {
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

function EmptyListNote({children}: { children: ReactNode }) {
    return (
        <p className="rounded-lg bg-muted/40 p-3 text-xs leading-relaxed text-muted-foreground">
            {children}
        </p>
    );
}