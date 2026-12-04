import {cn} from 'cn';

type TimelineCrosshairProps = {
    x: number;
    variant: 'ruler' | 'plot';
    label?: string;
    scrollLeft?: number;
    viewportWidth?: number;
};

const LABEL_EDGE_THRESHOLD_PX = 40;

export function TimelineCrosshair({
                                      x,
                                      variant,
                                      label,
                                      scrollLeft = 0,
                                      viewportWidth = 0,
                                  }: TimelineCrosshairProps) {
    const labelAlignment = x - scrollLeft < LABEL_EDGE_THRESHOLD_PX
        ? ''
        : scrollLeft + viewportWidth - x < LABEL_EDGE_THRESHOLD_PX ? '-translate-x-full' : '-translate-x-1/2';

    return (
        <>
            <div className={cn(
                'pointer-events-none absolute w-px',
                variant === 'plot' ? 'inset-y-0 z-10 bg-foreground/40' : 'inset-y-0 bg-foreground/50',
            )}
                 style={{left: x}}
            />

            {variant === 'ruler' && label && (
                <div className={cn('pointer-events-none absolute top-0.5 z-20', labelAlignment,)} style={{left: x}}>
                    <span
                        className="block whitespace-nowrap rounded-sm bg-foreground px-1 py-px text-[9px] font-medium tabular-nums text-background">
                        {label}
                    </span>
                </div>
            )}
        </>
    );
}
