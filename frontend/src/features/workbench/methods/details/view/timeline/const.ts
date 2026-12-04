// Vertical geometry of the timeline, in CSS pixels. These drive both the
// layout math and the rendered heights (via inline styles), so there is no
// px/rem pair to keep in sync: a larger root font size can no longer desync
// the row math from the rendered rows.
export const ROW_HEIGHT_PX = 40;
export const RULER_HEIGHT_PX = 32;