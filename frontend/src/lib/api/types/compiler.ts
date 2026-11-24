export const Compiler = {
    C1: 'C1',
    C2: 'C2',
    STALE_TASK: 'STALE_TASK',
} as const;

export type Compiler = typeof Compiler[keyof typeof Compiler];

export const COMPILER_LABELS: Record<Compiler, string> = {
    [Compiler.C1]: 'C1',
    [Compiler.C2]: 'C2',
    [Compiler.STALE_TASK]: 'Stale',
};