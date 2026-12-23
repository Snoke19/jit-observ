import type {CompilationTimelineEntry} from './api/types.ts';
import type {CompilationKind} from './api/types/compilationKind.ts';
import type {Compiler} from './api/types/compiler.ts';
import type {Level} from './api/types/level.ts';

export function getCompiler(entry: CompilationTimelineEntry): Compiler | null {
    return entry.task?.compiler ?? entry.nmethod?.compiler ?? null;
}

export function getCompilationKind(entry: CompilationTimelineEntry): CompilationKind | null {
    const taskKind = entry.task?.compilationKind ?? null;
    if (taskKind !== null && taskKind !== 'UNKNOWN') return taskKind;

    const nmethodKind = entry.nmethod?.compilationKind ?? null;
    if (nmethodKind !== null && nmethodKind !== 'UNKNOWN') return nmethodKind;

    return taskKind ?? nmethodKind;
}

export function getCompilationLevel(entry: CompilationTimelineEntry): Level | null {
    return entry.nmethod?.level
        ?? entry.task?.level
        ?? entry.queued?.level
        ?? (getCompiler(entry) === 'C2' ? 'LEVEL_4' : null);
}
