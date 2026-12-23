import type {EChartsType} from 'echarts/core';
import {init} from 'echarts/core';
import type {EChartsOption, SetOptionOpts} from 'echarts';
import {useEffect, useRef, useState} from 'react';

export function useThemeRevision(): number {
    const [revision, setRevision] = useState(0);

    useEffect(() => {
        const observer = new MutationObserver(() => setRevision(r => r + 1));
        observer.observe(document.documentElement, {attributes: true, attributeFilter: ['class']});
        return () => observer.disconnect();
    }, []);

    return revision;
}

export function useEchartsChart() {
    const elementRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<EChartsType | null>(null);
    const [themeRevision, setThemeRevision] = useState(0);

    useEffect(() => {
        const observer = new MutationObserver(() => setThemeRevision(r => r + 1));
        observer.observe(document.documentElement, {attributes: true, attributeFilter: ['class']});
        return () => observer.disconnect();
    }, []);

    useEffect(() => {
        const element = elementRef.current;
        if (!element) return;

        const chart = init(element, undefined, {renderer: 'svg'});
        chartRef.current = chart;

        const resizeObserver = typeof ResizeObserver === 'undefined'
            ? null
            : new ResizeObserver(() => chart.resize());
        resizeObserver?.observe(element);

        return () => {
            resizeObserver?.disconnect();
            chart.dispose();
            chartRef.current = null;
        };
    }, []);

    return {elementRef, chartRef, themeRevision};
}

export function useEchartsOption(chartRef: React.RefObject<EChartsType | null>,
                                 option: EChartsOption,
                                 setOptionOpts?: SetOptionOpts) {
    useEffect(() => {
        chartRef.current?.setOption(option, setOptionOpts);
    }, [chartRef, option, setOptionOpts]);
}