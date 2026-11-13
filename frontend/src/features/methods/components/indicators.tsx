import {Badge} from '@/components/ui/badge.tsx';
import {cn} from 'cn';
import {
    COMPILER_LABELS,
    type CompilerKey,
    LEVEL_LABELS,
    METHOD_STATUS_LABELS,
    type MethodStatus,
} from '../method-summary.ts';

export function CompilerBadge({compiler}: { compiler: CompilerKey }) {
    switch (compiler) {
        case 'c2':
            return <Badge className="bg-primary/10 text-primary">{COMPILER_LABELS[compiler]}</Badge>;
        case 'c1':
            return <Badge variant="secondary">{COMPILER_LABELS[compiler]}</Badge>;
        case 'c2n':
            return <Badge variant="outline" className="text-muted-foreground">{COMPILER_LABELS[compiler]}</Badge>;
        case 'unknown':
            return <span className="text-xs text-muted-foreground">Unknown</span>;
    }
}

export function LevelBadge({level}: { level: number | null }) {
    if (level === null) {
        return <span className="text-xs text-muted-foreground">-</span>;
    }

    const label = LEVEL_LABELS[level];

    return (
        <span title={label ? `Tier ${level} - ${label}` : `Tier ${level}`}
              className="font-mono text-xs tabular-nums text-foreground">
            L{level}
        </span>
    );
}

const STATUS_BADGE_CLASSNAMES: Record<MethodStatus, string> = {
    emitted: 'bg-success/10 text-success',
    invalidated: 'border-transparent bg-warning/10 text-warning',
    deoptimized: 'border-transparent bg-warning/10 text-warning',
    failed: '',
    unfinished: 'text-muted-foreground',
    'not-emitted': 'text-muted-foreground',
};

export function MethodStatusBadge({status}: { status: MethodStatus }) {
    if (status === 'failed') {
        return <Badge variant="destructive">{METHOD_STATUS_LABELS[status]}</Badge>;
    }

    return (
        <Badge
            variant={status === 'emitted' || status === 'invalidated' || status === 'deoptimized' ? 'secondary' : 'outline'}
            className={cn(STATUS_BADGE_CLASSNAMES[status])}>
            {METHOD_STATUS_LABELS[status]}
        </Badge>
    );
}
