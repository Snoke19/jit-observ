---
name: Obsidian Telemetry
colors:
  surface: '#0f131c'
  surface-dim: '#0f131c'
  surface-bright: '#353942'
  surface-container-lowest: '#0a0e16'
  surface-container-low: '#181c24'
  surface-container: '#1c2028'
  surface-container-high: '#262a33'
  surface-container-highest: '#31353e'
  on-surface: '#dfe2ee'
  on-surface-variant: '#bcc9cd'
  inverse-surface: '#dfe2ee'
  inverse-on-surface: '#2c3039'
  outline: '#869397'
  outline-variant: '#3d494c'
  surface-tint: '#4cd7f6'
  primary: '#4cd7f6'
  on-primary: '#003640'
  primary-container: '#06b6d4'
  on-primary-container: '#00424f'
  inverse-primary: '#00687a'
  secondary: '#4edea3'
  on-secondary: '#003824'
  secondary-container: '#00a572'
  on-secondary-container: '#00311f'
  tertiary: '#d0bcff'
  on-tertiary: '#3c0091'
  tertiary-container: '#b395ff'
  on-tertiary-container: '#4900ae'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  primary-fixed: '#acedff'
  primary-fixed-dim: '#4cd7f6'
  on-primary-fixed: '#001f26'
  on-primary-fixed-variant: '#004e5c'
  secondary-fixed: '#6ffbbe'
  secondary-fixed-dim: '#4edea3'
  on-secondary-fixed: '#002113'
  on-secondary-fixed-variant: '#005236'
  tertiary-fixed: '#e9ddff'
  tertiary-fixed-dim: '#d0bcff'
  on-tertiary-fixed: '#23005c'
  on-tertiary-fixed-variant: '#5516be'
  background: '#0f131c'
  on-background: '#dfe2ee'
  surface-variant: '#31353e'
typography:
  headline-xl:
    fontFamily: Inter
    fontSize: 24px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Inter
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 24px
    letterSpacing: -0.015em
  headline-md:
    fontFamily: Inter
    fontSize: 15px
    fontWeight: '600'
    lineHeight: 20px
    letterSpacing: -0.01em
  body-md:
    fontFamily: Inter
    fontSize: 13px
    fontWeight: '400'
    lineHeight: 18px
  body-sm:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  mono-lg:
    fontFamily: JetBrains Mono
    fontSize: 13px
    fontWeight: '500'
    lineHeight: 18px
  mono-md:
    fontFamily: JetBrains Mono
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  mono-sm:
    fontFamily: JetBrains Mono
    fontSize: 11px
    fontWeight: '400'
    lineHeight: 14px
  label-xs:
    fontFamily: JetBrains Mono
    fontSize: 10px
    fontWeight: '600'
    lineHeight: 12px
    letterSpacing: 0.04em
rounded:
  sm: 0.125rem
  DEFAULT: 0.25rem
  md: 0.375rem
  lg: 0.5rem
  xl: 0.75rem
  full: 9999px
spacing:
  gutter: 0.5rem
  gutter-desktop: 0.75rem
  margin: 0.5rem
  margin-desktop: 1rem
  space-xs: 0.25rem
  space-sm: 0.375rem
  space-md: 0.5rem
  space-lg: 0.75rem
  space-xl: 1rem
---

> **SUPERSEDED (2026-10-26):** The Obsidian Telemetry system in this document is retired. The app's styles were reset to
> stock shadcn (`base-nova`, neutral — preset `b2Oe`) in `src/index.css`. This file is kept only as history for a future
> re-theme; do not use its `surface-*`/`space-*`/typography class names — they no longer exist.

## Brand & Style

This design system is tailored for systems engineers, JVM performance architects, and infrastructure specialists
troubleshooting low-latency runtimes under heavy loads. The aesthetic merges precision engineering with high-density
data instrumentation: clean, razor-sharp, distraction-free, and hyper-legible.

The visual style blends modern technical minimalism with terminal-native brutalist accents. It relies on subtle dark
surface stratification, crisp 1px borders, and vivid functional telemetry accents to convey immediate operational status
without UI fatigue. Interfaces should evoke the precision and control of a high-end avionics cockpit or advanced
debugger environment. Every pixel conveys information; decorative padding is strictly minimized in favor of signal
density.

## Colors

The palette is engineered around dark slate and obsidian foundational surfaces, calibrated to eliminate eye strain
during multi-hour profiling and memory inspection sessions. Telemetry tokens follow strict JVM compilation and execution
semantics:

- **Surface Layers:**
    - `canvas-base`: `#0B0F17` (Deep Obsidian for root canvas and application viewport)
    - `surface-panel`: `#111827` (Base panel, code canvas, and docking bay backgrounds)
    - `surface-elevated`: `#1E293B` (Inspectors, active tabs, floating tooltips, and toolbars)
    - `border-subtle`: `#1E293B` (Hairline component separators)
    - `border-prominent`: `#334155` (Panel dividers, grid lines, structural frames)

- **Telemetry & Diagnostic Accents:**
    - `telemetry-cyan` (`#06B6D4`): Primary system focus, active threads, memory pointers, and interactive selections.
    - `tier-c2-emerald` (`#10B981`): Hot Tier 4 C2 compiled methods, stable steady-state JIT execution.
    - `tier-c1-amber` (`#F59E0B`): Tier 1–3 C1 baseline compilation tiers, warmup phase, warm loops.
    - `deopt-coral` (`#EF4444`): Method deoptimizations, uncommon traps, runtime bails, compilation failures.
    - `jfr-violet` (`#8B5CF6`): JDK Flight Recorder (JFR) timeline markers, GC pauses, lock contention events.

- **Data Readability Scales:**
    - Text primary is fixed to `#F8FAFC` (`slate-50`), secondary labels to `#94A3B8` (`slate-400`), and
      disabled/line-number states to `#475569` (`slate-600`).

## Typography

Typography prioritizes information parsing speed, structural tabular alignment, and visual separation between interface
metadata and runtime code:

- **Inter** handles high-level navigational chrome, modal headers, contextual descriptions, and form controls. It
  provides neutral, un-opinionated structure.
- **JetBrains Mono** is used for all runtime telemetry, assembly offsets, bytecode instructions, method signatures,
  flamegraph stack frames, thread IDs, and memory metrics. Tabular figures (`tnum`) and slashed zeros must be enabled
  globally for monospaced metrics.
- Scales are condensed by design (starting at 10px and topping out at 24px) to maximize screen real estate for deep call
  stacks, concurrent thread pools, and live JIT timeline streams.

## Layout & Spacing

The layout is built on a high-density, multi-pane dock model with collapsible panels, split-screen diff viewports, and
synchronized horizontal timeline grids.

- **Grid & Panes:** Root desktop viewports use a fluid flex/grid split layout with rigid minimum panel sizes (min 280px
  for sidebar telemetry trees, min 480px for disassembly/flamegraph viewports). Panes are divided by 1px resizable
  splitters.
- **Micro Spacing Rhythm:** Spacing is strictly based on a 4px baseline (`0.25rem` increments). Padding inside metric
  tiles, data tables, and tree nodes sits between `4px` (`space-xs`) and `8px` (`space-md`) to ensure critical metrics
  remain visible above the fold.
- **Adaptive Reflow:** While the primary target is dual-monitor or wide desktop developer workstations (`>= 1440px`),
  smaller viewports (`< 1024px`) reflow multi-column split panes into tabbed panel switchers, locking vertical scroll
  synchronization across active panels.

## Elevation & Depth

This design system avoids heavy shadows, blurred skeuomorphism, and generic drop glows. Depth is communicated strictly
through surface layering and perimeter delineation:

- **Tonal Layering:** Z-index hierarchy is expressed through luminosity steps:
    - Base canvas sits at `#0B0F17`.
    - Recessed data panels, terminal views, and code viewports use `#070A0F`.
    - Structural cards, inspection drawers, and sidebars elevate to `#111827`.
    - Hover highlights, command palettes, and floating contextual inspectors step up to `#1E293B`.
- **Crisp Structural Outlines:** Every card, cell block, and split panel uses a clean 1px solid stroke in `#1E293B` or
  `#334155`.
- **Telemetry Glows:** Active debugging breakpoints, deoptimization callouts, and live execution cursors leverage subtle
  outer halo accents (`box-shadow: 0 0 10px -2px rgba(COLOR, 0.45)`), drawing instant attention to runtime anomalies.

## Shapes

The interface embraces a compact, technical geometric discipline:

- `roundedness: 1` (`0.25rem` / `4px` base border radius): Applied uniformly to buttons, text inputs, metric chips, and
  panel cards.
- Internal data table cells, flamegraph frame bars, timeline blocks, and disassembly line highlights remain completely
  squared (`0px`) to prevent visual gaps and alignment stutter across dense data matrices.
- Badges and micro-status tags utilize a slightly tighter `2px` radius for crisp alignment alongside monospaced method
  labels.

## Components

### Buttons & Action Controls

- **Primary Action (Execute/Profile):** Background in `#06B6D4` with `#0B0F17` bold typography; active state deepens
  with 1px inset ring.
- **Secondary/Utility:** Transparent background with `#334155` border, text in `#F8FAFC`, hovering to `#1E293B`.
- **Density:** Compact vertical padding of `4px` to `6px`, horizontal padding of `10px`, icon scale `14px`.

### Telemetry Chips & Optimization Badges

- **Tier 4 C2 Badge1:** Background `rgba(16, 185, 129, 0.12)`, border `rgba(16, 185, 129, 0.35)`, text `#10B981`.
- **Tier 1–3 C1 Badge1:** Background `rgba(245, 158, 11, 0.12)`, border `rgba(245, 158, 11, 0.35)`, text `#F59E0B`.
- **Deopt / Trap Alert Chip:** Background `rgba(239, 68, 68, 0.15)`, border `rgba(239, 68, 68, 0.4)`, text `#EF4444`.
- **Typography:** `label-xs` monospaced font, uppercase, strict `2px` rounded corners.

### Tables & Method Trees

- **Row Architecture:** Dense `24px` to `28px` row heights. Alternating rows alternate seamlessly between `#0B0F17` and
  `#0E1420`.
- **Selection State:** Left edge accent bar (2px solid `#06B6D4`) with background wash `rgba(6, 182, 212, 0.08)`.
- **Grid Lines:** Hairline vertical and horizontal dividers using `#1E293B`.

### Flamegraph Visual Palette

- Stack frames use programmatic saturation mapped to compile tier and sample frequency:
    - C2 Compiled: `#059669` transitioning to `#10B981`
    - C1 Compiled / Inlined: `#D97706` transitioning to `#F59E0B`
    - Native / Kernel: `#64748B` to `#94A3B8`
    - Invalidation / Trap Hotspots: `#DC2626` to `#EF4444`
- Frame border: 1px contrast stroke in `#0B0F17` to ensure delineation between concurrent micro-frames.

### Code & Assembly Inspection Panels

- Darkened background (`#070A0F`) with gutter column displaying line numbers and hex offsets in `#475569`.
- Dynamic inline annotations for branch mispredictions, deopt bailouts, and vectorization notes highlighted directly
  between code lines with left accent borders matching their telemetry type.