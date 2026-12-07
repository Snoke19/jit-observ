import {cleanup, render, screen,} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import MethodTimeline from "@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx";

let viewportWidth = 1000;
const clientWidthDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientWidth');
const clientHeightDescriptor = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientHeight');

class TestResizeObserver {
    static instances: TestResizeObserver[] = [];

    readonly callback: ResizeObserverCallback;

    constructor(callback: ResizeObserverCallback) {
        this.callback = callback;
        TestResizeObserver.instances.push(this);
    }
}

beforeEach(() => {
    viewportWidth = 1000;
    TestResizeObserver.instances = [];
    vi.stubGlobal('ResizeObserver', undefined);
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? viewportWidth : 0;
        },
    });
    Object.defineProperty(HTMLElement.prototype, 'clientHeight', {
        configurable: true,
        get() {
            return this.classList.contains('overflow-auto') ? 400 : 0;
        },
    });
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    if (clientWidthDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientWidth', clientWidthDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientWidth?: number }).clientWidth;
    }
    if (clientHeightDescriptor) {
        Object.defineProperty(HTMLElement.prototype, 'clientHeight', clientHeightDescriptor);
    } else {
        delete (HTMLElement.prototype as { clientHeight?: number }).clientHeight;
    }
});

function viewport(): HTMLDivElement {
    const track = screen.getByRole('region', {name: 'Compilation timeline track'}) as HTMLDivElement;
    Object.defineProperty(track, 'scrollWidth', {
        configurable: true,
        get: () => contentWidth(track),
    });
    return track;
}

function contentWidth(track = viewport()): number {
    const width = Number.parseFloat((track.firstElementChild as HTMLElement).style.width);
    expect(Number.isFinite(width)).toBe(true);
    return width;
}

describe('MethodTimeline', () => {
    it('renders one centered empty state without the timeline panels when there are no entries', () => {
        render(<MethodTimeline entries={[]}/>);

        expect(screen.getAllByText('No compilation attempts were recorded.')).toHaveLength(1);
        expect(screen.queryByRole('list', {name: 'Compilation attempts'})).toBeNull();
        expect(screen.queryByRole('region', {name: 'Compilation timeline track'})).toBeNull();
    });
});
