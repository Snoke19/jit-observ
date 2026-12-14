import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, it} from 'vitest';
import {CompilationTimelineChart} from '@/features/workbench/compilation-timeline/view/CompilationTimelineChart.tsx';

afterEach(cleanup);

it('dumps the svg paths', () => {
    Object.defineProperty(HTMLElement.prototype, 'clientWidth', {configurable: true, get: () => 1000});
    Object.defineProperty(HTMLElement.prototype, 'clientHeight', {configurable: true, get: () => 352});

    render(<CompilationTimelineChart points={[{timestamp: 0, index: 1}, {timestamp: 10.505, index: 200}]}/>);

    const svg = screen.getByRole('img').querySelector('svg')!;
    const dump = [...svg.querySelectorAll('path, line, rect, text')].map(el =>
        `${el.tagName}: ${[...el.attributes].map(a => `${a.name}=${a.value.slice(0, 60)}`).join(' | ')}`,
    ).join('\n');
    throw new Error(dump);
});
