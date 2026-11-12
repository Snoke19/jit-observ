import {Hourglass,} from 'lucide-react';
import type {ParserState} from '../hooks/useSessionWorkbench.ts';
import {ParserReport} from "@/features/workbench/views/ParserReport.tsx";

type ParserReportViewProps = {
    parser: ParserState;
};

export function ParserReportView({parser}: ParserReportViewProps) {
    if (parser.status === 'unavailable') {
        return (
            <div className="flex items-start gap-2 rounded-lg bg-muted/40 p-4 text-sm text-muted-foreground">
                <Hourglass aria-hidden="true" size={18} className="mt-0.5 shrink-0"/>
                <p>
                    Parser info becomes available after the compilation log is processed.
                </p>
            </div>
        );
    }

    return <ParserReport info={parser.info}/>;
}
