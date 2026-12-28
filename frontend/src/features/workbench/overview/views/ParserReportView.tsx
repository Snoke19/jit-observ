import type {ParserInfo} from '@/lib/api/types.ts';
import {Separator} from "@/components/ui/separator.tsx";
import {LogSourceJvm} from "@/features/workbench/overview/views/LogSourceJvm.tsx";
import {Glance} from "@/features/workbench/overview/views/Glance.tsx";
import {DiagnosticsSection} from "@/features/workbench/overview/views/DiagnosticsSection.tsx";

export function ParserReportView({info}: { info: ParserInfo }) {
    const parseErrorItems = info.parseErrors;

    return (
        <div className="flex flex-col gap-3">
            <Separator/>
            <Glance info={info} parseErrorItems={parseErrorItems}/>
            <Separator/>
            <LogSourceJvm info={info}/>
            <Separator/>
            <DiagnosticsSection info={info} parseErrorItems={parseErrorItems}/>
            <Separator/>
        </div>
    );
}