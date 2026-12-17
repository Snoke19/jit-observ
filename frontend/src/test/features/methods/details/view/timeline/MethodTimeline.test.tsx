import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';
import MethodTimeline from '@/features/workbench/methods/details/view/timeline/MethodTimeline.tsx';
import {nmethod, queued, task, timelineEntry} from './timelineEntry.ts';

vi.mock('echarts/core', () => ({
    init: () => ({
        setOption: vi.fn(),
        resize: vi.fn(),
        dispose: vi.fn(),
        on: vi.fn(),
        off: vi.fn(),
    }),
    use: vi.fn(),
    graphic: {clipRectByRect: vi.fn()},
}));

afterEach(cleanup);

describe('MethodTimeline', () => {
    it('renders one centered empty state without the timeline chart when there are no entries', () => {
        render(<MethodTimeline entries={[]}/>);

        expect(screen.getAllByText('No compilation attempts were recorded.')).toHaveLength(1);
        expect(screen.queryByRole('img', {name: 'Method compilation timeline chart'})).toBeNull();
    });

    it('renders the attempt rows and ECharts timeline chart when entries are present', () => {
        render(
            <MethodTimeline
                entries={[
                    timelineEntry({
                        compileId: '42',
                        queued: queued(0.5),
                        task: task(1.0),
                        nmethod: nmethod(2.0),
                    }),
                ]}
            />,
        );

        expect(screen.getAllByText('#42').length).toBeGreaterThanOrEqual(1);
        expect(screen.getByRole('img', {name: 'Method compilation timeline chart'})).not.toBeNull();
    });
});
