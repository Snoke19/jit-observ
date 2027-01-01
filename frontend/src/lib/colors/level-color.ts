import type {Level} from '@/lib/api/types/level.ts';

const LEVEL_TOKENS: Record<Level, string> = {
    LEVEL_0: '--level-0',
    LEVEL_1: '--level-1',
    LEVEL_2: '--level-2',
    LEVEL_3: '--level-3',
    LEVEL_4: '--level-4',
};

export function levelToken(level: Level | null): string | null {
    return level !== null && Object.hasOwn(LEVEL_TOKENS, level)
        ? LEVEL_TOKENS[level] : null;
}