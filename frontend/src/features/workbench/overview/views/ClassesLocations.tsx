import type {ReactNode} from "react";
import {ClassLocationsExplorer} from "@/features/workbench/overview/views/ClassLocationsExplorer.tsx";
import {ReportSection} from "../components/ReportSection";
import type {ParserInfoProps} from "@/features/workbench/overview/components/types.ts";

export function ClassesLocations({info}: ParserInfoProps) {
    const applicationPackage =
        info.mainClass && info.mainClass.lastIndexOf('.') >= 0 ?
            info.mainClass.slice(0, info.mainClass.lastIndexOf('.')) : null;

    return (
        <ReportSection title="Classes and locations"
                       description="Logged locations may refer to paths on the machine that produced the log.">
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
        </ReportSection>
    )
}

function EmptyListNote({children}: { children: ReactNode }) {
    return (
        <p className="rounded-lg bg-muted/40 p-3 text-xs leading-relaxed text-muted-foreground">
            {children}
        </p>
    );
}
