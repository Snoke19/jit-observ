import {describe, expect, it} from 'vitest';
import {scaleLinear} from 'd3';
import {
    computeRulerTicks,
    createTickFormatter,
    layoutMajorTickLabels,
    timeUnitForStep
} from "@/features/workbench/methods/details/view/timeline/ruler/ruler.ts";

const budget = {targetPixelsPerTick: 80, minTickCount: 2, maxTickCount: 40};

function expectFiniteModel(model: ReturnType<typeof computeRulerTicks>) {
    expect(model.majors.length).toBeGreaterThan(0);
    expect(Number.isFinite(model.step)).toBe(true);
    expect(Number.isFinite(model.minorStep)).toBe(true);
    expect(Number.isFinite(model.minorSpacingPx)).toBe(true);
    expect(model.majors.every(Number.isFinite)).toBe(true);
    expect(model.minors.every(({value}) => Number.isFinite(value))).toBe(true);
}

describe('ruler tick generation', () => {
    it.each([
        ['zero duration', scaleLinear().domain([0, 0]).range([0, 500])],
        ['identical timestamps', scaleLinear().domain([4, 4]).range([0, 500])],
    ])('returns one finite major for a %s domain', (_name, scale) => {
        const model = computeRulerTicks(
            scale,
            {scrollLeft: 0, viewportWidth: 500, contentWidth: 500},
            48,
            budget,
        );

        expectFiniteModel(model);
        expect(model.majors).toHaveLength(1);
        expect(model.step).toBe(0);
        expect(model.minors).toHaveLength(0);
    });

    it('synthesizes an aligned major when the visible window has no D3 ticks', () => {
        const scale = scaleLinear().domain([0, 10]).range([0, 1000]);
        const model = computeRulerTicks(
            scale,
            {scrollLeft: 0, viewportWidth: 0, contentWidth: 0},
            0,
            budget,
        );

        expectFiniteModel(model);
        expect(model.majors).toEqual([0]);
        expect(model.step).toBe(0);
    });

    it('keeps single-timestamp and very small domains finite and aligned', () => {
        const scale = scaleLinear().domain([0, 1e-300]).range([0, 1000]);
        const model = computeRulerTicks(
            scale,
            {scrollLeft: 0, viewportWidth: 1000, contentWidth: 1000},
            48,
            budget,
        );
        const formatTick = createTickFormatter(model.step, model.unit);

        expectFiniteModel(model);
        expect(model.step).toBeGreaterThan(0);
        expect(formatTick(model.majors[0])).not.toMatch(/NaN|Infinity/);
        expect(formatTick(Number.NaN)).toBe('—');
        expect(createTickFormatter(0.1, timeUnitForStep(0.1))(1e308)).toContain('1e+308 s');
        expect(model.minors.some(({value}) => model.majors.includes(value))).toBe(false);
    });

    it('returns a finite ruler when the scale itself is invalid', () => {
        const scale = scaleLinear()
            .domain([Number.NaN, Number.POSITIVE_INFINITY])
            .range([Number.NaN, Number.POSITIVE_INFINITY]);
        const model = computeRulerTicks(
            scale,
            {scrollLeft: Number.NaN, viewportWidth: Number.POSITIVE_INFINITY, contentWidth: 0},
            Number.POSITIVE_INFINITY,
            budget,
        );

        expectFiniteModel(model);
        expect(model.majors).toEqual([0]);
        expect(createTickFormatter(Number.POSITIVE_INFINITY, timeUnitForStep(Number.POSITIVE_INFINITY))(Number.POSITIVE_INFINITY)).toBe('—');
    });

    it('formats extreme zoom domains without non-finite labels', () => {
        const scale = scaleLinear().domain([0, 1e300]).range([0, 16_000_000]);
        const model = computeRulerTicks(
            scale,
            {scrollLeft: 0, viewportWidth: 16_000_000, contentWidth: 16_000_000},
            48,
            budget,
        );
        const formatTick = createTickFormatter(model.step, model.unit);

        expectFiniteModel(model);
        expect(formatTick(model.majors[model.majors.length - 1])).not.toMatch(/NaN|Infinity/);
    });

    it.each([
        [0.001, 0.001, '1 ms'],
        [1, 1, '1 s'],
        [60, 60, '1 min'],
    ])('formats %s-second tick steps with the matching time unit', (step, value, expected) => {
        expect(createTickFormatter(step, timeUnitForStep(step))(value)).toBe(expected);
    });

    it('aligns edge labels and leaves adequate space between visible major labels', () => {
        const scale = scaleLinear().domain([0, 200]).range([0, 200]);
        const labels = layoutMajorTickLabels([0, 100, 200], scale, () => '10.0 s', 0, 200);
        const intervals = labels.map(({leftPx, align}) => {
            const width = '10.0 s'.length * 6 + 8;
            return align === 'left' ? [leftPx, leftPx + width]
                : align === 'right' ? [leftPx - width, leftPx]
                    : [leftPx - width / 2, leftPx + width / 2];
        });

        expect(labels.map(({align}) => align)).toEqual(['left', 'center', 'right']);
        for (let index = 1; index < intervals.length; index += 1) {
            expect(intervals[index][0]).toBeGreaterThanOrEqual(intervals[index - 1][1] + 2);
        }
    });
});
