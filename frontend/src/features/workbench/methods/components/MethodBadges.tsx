import {Badge} from '@/components/ui/badge.tsx';
import {COMPILER_LABELS, type CompilerKey} from '../method-summary.ts';

const COMPILER_BADGE_CLASS: Partial<Record<CompilerKey, string>> = {
    c1: 'bg-info/10 text-info',
    c2: 'bg-success/10 text-success',
};

/**
 * Compiler badge for the Compilation column: the compiler of the method's
 * latest compilation attempt ("c1"/"c2"; c2n stubs and unknown compilers
 * render as C2N/Unknown).
 */
export function CompilerBadge({compiler}: { compiler: CompilerKey }) {
    const tone = COMPILER_BADGE_CLASS[compiler];
    if (tone) {
        return <Badge className={tone}>{COMPILER_LABELS[compiler]}</Badge>;
    }

    if (compiler === 'c2n') {
        return <Badge variant="outline" className="text-muted-foreground">{COMPILER_LABELS[compiler]}</Badge>;
    }

    return <span className="text-xs text-muted-foreground">{COMPILER_LABELS[compiler]}</span>;
}
