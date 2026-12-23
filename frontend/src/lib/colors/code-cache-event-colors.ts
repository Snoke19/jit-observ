import type {CodeCacheEventType} from "@/lib/api/types.ts";

export type CodeCacheEventStyle = {
    label: string;
    token: string;
    title: string;
};

const EVENT_STYLES: Record<CodeCacheEventType, CodeCacheEventStyle> = {
    COMPILATION: {
        label: 'Compilation',
        token: '--code-cache-event-compilation',
        title: 'Compilation — code cache measurement recorded during compilation',
    },
    SWEEPER: {
        label: 'Sweep',
        token: '--code-cache-event-sweeper',
        title: 'Sweeper — code cache cleanup event',
    },
    CACHE_FULL: {
        label: 'Code Cache Full',
        token: '--code-cache-event-full',
        title: 'Code Cache Full — code cache capacity exhausted',
    },
};

export function codeCacheEventStyle(type: CodeCacheEventType): CodeCacheEventStyle {
    return EVENT_STYLES[type];
}