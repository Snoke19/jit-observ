import type {CompilationTimelineEntry} from "@/lib/api/types.ts";

export type Attempt = {
    key: string;
    entry: CompilationTimelineEntry;
};