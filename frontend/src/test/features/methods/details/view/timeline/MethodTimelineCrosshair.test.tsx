import {cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, expect, it} from 'vitest';
import type {CompilationTimelineEntry} from '@/lib/api/types.ts';
import MethodTimeline from "@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx";

const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');

afterEach(() => {
    cleanup();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
});

const entry: CompilationTimelineEntry = {
    compileId: '1',
    failureReason: null,
    failed: false,
    stale: false,
    emitted: true,
    compiler: 'C2',
    compilationKind: null,
    level: 'LEVEL_4',
    queuedSeconds: 0,
    compileStartSeconds: 0.5,
    methodEmitSeconds: 1,
    iicount: null,
    nativeSize: null,
};

const shortEntry: CompilationTimelineEntry = {
    ...entry,
    compileStartSeconds: 0.05,
    methodEmitSeconds: 0.1,
};

it('walks the readout one gradation per pixel and hides the crosshair on leave or a new scale', async () => {
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? 1000 : 0;
        },
    });
    const {container, rerender} = render(<MethodTimeline entries={[entry]}/>);

    const track = screen.getByRole('region', {name: 'Compilation timeline track'});
    const crosshairLabel = () => container.querySelector<HTMLElement>('[data-crosshair="label"]');

    const move = async (clientX: number) => {
        fireEvent.pointerMove(track, {clientX, clientY: 20});
        await waitFor(() => expect(crosshairLabel()?.parentElement?.style.left).toBe(`${clientX}px`));
        return crosshairLabel()!.textContent!;
    };

    // ~1 ms per pixel at this zoom: whole numbers, and one pixel moves one gradation.
    const first = await move(300);
    expect(first).toMatch(/^\d+ ms$/);
    const second = await move(301);
    expect(second).toMatch(/^\d+ ms$/);
    const step = Number.parseFloat(second) - Number.parseFloat(first);
    expect(step).toBeGreaterThanOrEqual(1);
    expect(step).toBeLessThanOrEqual(2);

    expect(container.querySelector<HTMLElement>('[data-crosshair="plot"]')!.style.left).toBe('301px');
    expect(await move(10)).toBe('10 ms');

    // A new scale hides the line (its old x now means a different time), then
    // the same pixel reads with the finer precision the new scale needs.
    rerender(<MethodTimeline entries={[shortEntry]}/>);
    await waitFor(() => expect(crosshairLabel()).toBeNull());
    expect(await move(10)).toBe('1.0 ms');

    fireEvent.pointerLeave(track);
    await waitFor(() => expect(crosshairLabel()).toBeNull());
});
