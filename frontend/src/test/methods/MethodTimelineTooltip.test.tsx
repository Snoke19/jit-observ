import {cleanup, fireEvent, render, screen} from '@testing-library/react';
import {afterEach, expect, it} from 'vitest';
import {TooltipProvider} from '@/components/ui/tooltip.tsx';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';

const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');

afterEach(() => {
    cleanup();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
});

it('shows actual compilation metadata and durations from the short-interval hover target', async () => {
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? 1000 : 0;
        },
    });
    const entry: CompilationTimelineEntry = {
        compileId: '42',
        failureReason: 'unsupported layout',
        failed: true,
        stale: true,
        emitted: true,
        compiler: 'C2',
        compilationKind: 'OSR',
        level: 'LEVEL_4',
        queuedSeconds: 1,
        compileStartSeconds: 1.001,
        methodEmitSeconds: 1.5,
        iicount: null,
        nativeSize: null,
    };
    const {container} = render(
        <TooltipProvider delay={0}>
            <MethodTimeline entries={[entry]}/>
        </TooltipProvider>,
    );

    const queueTarget = () => screen.getByRole('button', {name: /queue wait details/});
    fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));
    expect(queueTarget()).toBeTruthy();
    fireEvent.click(screen.getByRole('button', {name: 'Zoom out'}));
    expect(queueTarget()).toBeTruthy();
    fireEvent.click(screen.getByRole('button', {name: 'Zoom in'}));

    const target = queueTarget();
    fireEvent.pointerEnter(target, {pointerType: 'mouse'});
    fireEvent.mouseEnter(target);

    const popup = await screen.findByText(/Compilation: 42/);
    const tooltip = popup.closest<HTMLElement>('[data-slot="tooltip-content"]')!;
    expect(tooltip.textContent).toContain('Compiler: C2');
    expect(tooltip.textContent).toContain('Compilation level: LEVEL_4');
    expect(tooltip.textContent).toContain('Compilation kind: OSR');
    expect(tooltip.textContent).toContain('Native method emitted: yes');
    expect(tooltip.textContent).toContain('Queued at: 1 s');
    expect(tooltip.textContent).toContain('Compile start: 1.001 s');
    expect(tooltip.textContent).toContain('Queue wait: 1 ms');
    expect(tooltip.textContent).toContain('Compilation duration: 499 ms');
    expect(tooltip.textContent).toContain('Failed: unsupported layout');
    expect(tooltip.textContent).toContain('Stale compilation');
    expect(container.querySelector('[data-outcome="stale"]')).not.toBeNull();
});

it('makes emission-only attempts keyboard-inspectable at their actual timestamp', async () => {
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? 1000 : 0;
        },
    });
    const entry: CompilationTimelineEntry = {
        compileId: '43',
        failureReason: null,
        failed: false,
        stale: false,
        emitted: true,
        compiler: 'C2',
        compilationKind: null,
        level: 'LEVEL_4',
        queuedSeconds: null,
        compileStartSeconds: null,
        methodEmitSeconds: 5,
        iicount: null,
        nativeSize: null,
    };
    const scaleReference: CompilationTimelineEntry = {
        ...entry,
        compileId: 'reference',
        queuedSeconds: 3,
        compileStartSeconds: 5,
        methodEmitSeconds: null,
    };
    const {container} = render(
        <TooltipProvider delay={0}>
            <MethodTimeline entries={[entry, scaleReference]}/>
        </TooltipProvider>,
    );

    const target = screen.getByRole('button', {name: 'Compilation 43, timestamp details'});
    const markerRow = target.closest<HTMLElement>('[data-outcome]')!;
    expect(markerRow.querySelectorAll('[data-phase]')).toHaveLength(0);

    const queueInterval = container.querySelector<HTMLElement>('[data-phase="queue-wait"]')!;
    const hitAreaCenter = Number.parseFloat(target.style.left) + Number.parseFloat(target.style.width) / 2;
    const renderedTimestampPosition = Number.parseFloat(queueInterval.style.left)
        + Number.parseFloat(queueInterval.style.width);
    expect(hitAreaCenter).toBeCloseTo(renderedTimestampPosition + 0.5, 1);

    fireEvent.focus(target);

    const popup = await screen.findByText(/Compilation: 43/);
    expect(popup.closest<HTMLElement>('[data-slot="tooltip-content"]')?.textContent)
        .toContain('Method emit: 5 s');
});
