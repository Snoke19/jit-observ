import {Button} from "@/components/ui/button.tsx";
import {cn} from "cn";

type FilterChipProps = {
    label: string;
    count: number;
    pressed: boolean;
    onClick: () => void;
    accentClassName?: string;
};

const numberFormatter = new Intl.NumberFormat('en-US');

export function FilterChip({label, count, pressed, onClick, accentClassName}: FilterChipProps) {
    const tinted = Boolean(accentClassName);

    return (
        <Button
            type="button"
            variant={tinted ? 'ghost' : pressed ? 'secondary' : 'ghost'}
            size="sm"
            aria-pressed={pressed}
            onClick={onClick}
            className={cn(
                'h-7 px-2 text-xs',
                tinted && accentClassName,
                tinted && pressed && 'ring-1 ring-inset ring-current/40',
            )}
        >
            {label}
            <span className={cn('tabular-nums', tinted ? 'opacity-70' : 'text-muted-foreground')}>
                {formatNumber(count)}
            </span>
        </Button>
    );
}

function formatNumber(value: number): string {
    return numberFormatter.format(value);
}