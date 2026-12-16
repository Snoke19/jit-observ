// Vertical geometry of the timeline, in CSS pixels. These drive both the
// layout math and the rendered heights (via inline styles), so there is no
// px/rem pair to keep in sync: a larger root font size can no longer desync
// the row math from the rendered rows.
export const ROW_HEIGHT_PX = 40;
export const RULER_HEIGHT_PX = 32;

// Horizontal geometry of the plot area, in CSS pixels: the gutter kept free at
// the right edge of the plot, and the padding the ruler adds around the
// visible window so labels do not pop in while scrolling.
export const PLOT_PADDING_RIGHT_PX = 24;
export const TICK_PAD_PX = 48;
export const TICK_PAD_VIEWPORT_FRACTION = 0.15;

// Widest content the browser lays out reliably. The zoom is clamped so the
// rendered scale always matches the displayed zoom percentage.
export const MAX_CONTENT_WIDTH_PX = 16_000_000;

// Zoom range plus the tick budget the ruler aims for.
export const TIMELINE_SCALE = {
    minZoom: 1,
    maxZoom: 4096,
    zoomStepFactor: 1.5,
    targetPixelsPerTick: 80,
    minTickCount: 2,
    maxTickCount: 40,
};
