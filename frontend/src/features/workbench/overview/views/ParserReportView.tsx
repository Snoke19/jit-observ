import type {ParserInfo} from '@/lib/api/types.ts';
import {Separator} from "@/components/ui/separator.tsx";
import {ClassesLocations} from "@/features/workbench/overview/views/ClassesLocations.tsx";
import {LogSourceJvm} from "@/features/workbench/overview/views/LogSourceJvm.tsx";
import {Glance} from "@/features/workbench/overview/views/Glance.tsx";
import {DiagnosticsSection} from "@/features/workbench/overview/views/DiagnosticsSection.tsx";

export function ParserReportView({info}: { info: ParserInfo }) {
    const parseErrorItems = getParseErrorItems(info);

    return (
        <div className="flex flex-col gap-3">
            <Separator/>
            <Glance info={info} parseErrorItems={parseErrorItems}/>
            <Separator/>
            <DiagnosticsSection info={info} parseErrorItems={parseErrorItems}/>
            <Separator/>
            <LogSourceJvm info={info}/>
            <Separator/>
            <ClassesLocations info={info}/>
        </div>
    );
}

function getParseErrorItems(info: ParserInfo): string[] {
    if (info.parseErrors.length > 0) return info.parseErrors;
    return info.hasParseError ? ['The parser reported a parse error, but no error details were provided.'] : [];
}
