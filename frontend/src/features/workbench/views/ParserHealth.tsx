import type {ParserInfo} from "@/lib/api";
import {CheckCircle2, CircleAlert, TriangleAlert} from "lucide-react";
import {HealthBanner} from "@/features/workbench/views/HealthBanner.tsx";

type ParserHealthProp = {
    info: ParserInfo;
    hasErrors: boolean;
}

/**
 * Parser health from the two independent report flags: `parseCompleted`
 * (the log's end-of-complete-log marker was found) and `hasParseError`.
 * They are deliberately not conflated with each other, with the session
 * state/status, or with analysis completeness.
 */
export function ParserHealth({info, hasErrors}: ParserHealthProp) {
    if (info.parseCompleted && !hasErrors) {
        return (
            <HealthBanner
                tone="success" icon={CheckCircle2}
                title="Parsing completed without reported errors"
                detail="The log's completion marker was found and the parser reported no parse errors. This describes
                the parse only — application classes may still be unresolved when no class locations were configured."/>
        );
    }

    if (info.parseCompleted && hasErrors) {
        return (
            <HealthBanner
                tone="error" icon={CircleAlert}
                title="Parsing completed with errors"
                detail="The log's completion marker was found, but the parser reported parse errors — see Diagnostics below."/>
        );
    }

    if (!info.parseCompleted && !hasErrors) {
        return (
            <HealthBanner
                tone="warning" icon={TriangleAlert}
                title="Parsing incomplete; no errors reported"
                detail="No completion marker was found in the log (it may be truncated), but the log parsed cleanly up to its end."/>
        );
    }

    return (
        <HealthBanner
            tone="error" icon={CircleAlert}
            title="Parsing incomplete with errors"
            detail="No completion marker was found in the log (it may be truncated) and the parser reported parse errors — see Diagnostics below."/>
    );
}