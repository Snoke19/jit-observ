import {Tooltip as TooltipPrimitive} from '@base-ui/react/tooltip';
import {cn} from 'cn';

export type TimelineTooltipRow = {
    label: string;
    value: string;
};

/** Collision props forwarded to every timeline tooltip so popups stay inside the card. */
export type TooltipClampProps = {
    collisionBoundary: Element | undefined;
    collisionPadding: number;
};

type TimelineTooltipContentProps = TooltipPrimitive.Popup.Props & {
    className?: string;
    collisionBoundary?: TooltipPrimitive.Positioner.Props['collisionBoundary'];
    collisionPadding?: TooltipPrimitive.Positioner.Props['collisionPadding'];
};

/**
 * Timeline-local tooltip content: visually identical to the shared
 * `TooltipContent` wrapper, but the positioner confines the popup to the
 * timeline card so popups near a plot edge shift/flip inside the card borders
 * instead of spilling past them. Exists because the shared wrapper must stay
 * a stock shadcn primitive — if the stock popup styling changes, mirror it here.
 */
export function TimelineTooltipContent({
                                           className,
                                           collisionBoundary,
                                           collisionPadding,
                                           children,
                                           ...props
                                       }: TimelineTooltipContentProps) {
    return (
        <TooltipPrimitive.Portal>
            <TooltipPrimitive.Positioner
                align="center"
                alignOffset={0}
                side="top"
                sideOffset={4}
                collisionBoundary={collisionBoundary}
                collisionPadding={collisionPadding}
                className="isolate z-50"
            >
                <TooltipPrimitive.Popup
                    data-slot="tooltip-content"
                    className={cn(
                        'z-50 inline-flex w-fit max-w-xs origin-(--transform-origin) items-center gap-1.5 rounded-md '
                        + 'bg-foreground px-3 py-1.5 text-xs text-background has-data-[slot=kbd]:pr-1.5 '
                        + 'data-[side=bottom]:slide-in-from-top-2 data-[side=inline-end]:slide-in-from-left-2 '
                        + 'data-[side=inline-start]:slide-in-from-right-2 data-[side=left]:slide-in-from-right-2 '
                        + 'data-[side=right]:slide-in-from-left-2 data-[side=top]:slide-in-from-bottom-2 '
                        + '**:data-[slot=kbd]:relative **:data-[slot=kbd]:isolate **:data-[slot=kbd]:z-50 '
                        + '**:data-[slot=kbd]:rounded-sm data-[state=delayed-open]:animate-in '
                        + 'data-[state=delayed-open]:fade-in-0 data-[state=delayed-open]:zoom-in-95 '
                        + 'data-open:animate-in data-open:fade-in-0 data-open:zoom-in-95 data-closed:animate-out '
                        + 'data-closed:fade-out-0 data-closed:zoom-out-95',
                        className,
                    )}
                    {...props}
                >
                    {children}
                    <TooltipPrimitive.Arrow
                        className="z-50 size-2.5 translate-y-[calc(-50%-2px)] rotate-45 rounded-xs bg-foreground fill-foreground data-[side=bottom]:top-1 data-[side=inline-end]:top-1/2! data-[side=inline-end]:-left-1 data-[side=inline-end]:-translate-y-1/2 data-[side=inline-start]:top-1/2! data-[side=inline-start]:-right-1 data-[side=inline-start]:-translate-y-1/2 data-[side=left]:top-1/2! data-[side=left]:-right-1 data-[side=right]:top-1/2! data-[side=right]:-left-1 data-[side=top]:-bottom-2.5"/>
                </TooltipPrimitive.Popup>
            </TooltipPrimitive.Positioner>
        </TooltipPrimitive.Portal>
    );
}

export function TooltipBody({title, rows}: { title: string; rows: TimelineTooltipRow[] }) {
    return (
        <span className="flex flex-col items-start gap-1">
            <span className="font-semibold">{title}</span>
            {rows.map(row => (
                <span key={row.label} className="flex w-full items-baseline justify-between gap-4">
                    <span className="text-background/70">{row.label}</span>
                    <span className="font-mono">{row.value}</span>
                </span>
            ))}
        </span>
    );
}
