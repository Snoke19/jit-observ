# JIT Observatory — Frontend

React 19 + TypeScript + Vite single-page app for browsing JIT workspaces and
profiling sessions. Workspaces and sessions are simple entry points; the core
of the product is the **session workbench**, where the HotSpot compilation-log
analysis views live: the parser report (health, diagnostics, class locations)
and the compiled-methods section.

The backend is a separate service (default `http://localhost:8080`).

## Getting started

```bash
npm install
npm run dev        # Vite dev server
```

Set `VITE_API_BASE_URL` in a `.env.local` file to point at another backend:

```bash
VITE_API_BASE_URL=http://localhost:8080
```

## Scripts

| Command         | What it does                            |
|-----------------|-----------------------------------------|
| `npm run dev`   | Start the dev server                    |
| `npm run build` | Typecheck (`tsc -b`) + production build |
| `npm run lint`  | ESLint                                  |
| `npm test`      | Vitest (single run)                     |

Verify in order: **lint → typecheck → test**.

## Project structure

```
src/
  app/          App root, router (router.tsx), layout (RootLayout, Topbar,
                PageContainer), top-level pages (NotFound)
  features/
    workspaces/ Workspace list: collection loader, workspace context loader
                (workspace existence + name for the session routes), table
                with create/edit/delete dialogs, route error boundary
    sessions/   Session list of a workspace: sessionsLoader (session list +
                workspace resolution in one request), table with create/upload
                and delete dialogs, route error boundary
    workbench/  Session workbench (parser report overview + compiled
                methods section) — the product core
  components/
    ui/         Stock shadcn/ui primitives ONLY (generated; do not hand-edit
                beyond what the shadcn CLI produces)
    common/     Project composites: dialog kit, fields, error/status panels,
                toolbar, table shell/styles
  lib/          API client (lib/api), route-error classification (lib/router),
                formatting helpers
  hooks/        Generic UI hooks: useDialogSubmit (dialog submit state),
                useDisclosure/useItemDialog (dialog open state),
                useFilter (list filtering), useTableRowNavigation
                (full-row click navigation)
  test/         Vitest suites (global fetch is stubbed; no API mocks)
```

Layout model: `RootLayout` is a permanent thin frame (top bar + routed
content, full viewport height). Ordinary pages opt into scrolling/padding
with `PageContainer`; the workbench controls its own full-height layout.

## Styling

Tailwind CSS **v4** (CSS-first — there is no `tailwind.config.js`) with shadcn
`base-nova` tokens. All theme values live as CSS variables in `src/index.css`
(`:root` = light, `.dark` = dark); `@theme inline` maps them to utilities.
The palette is a softened "comfort neutral" variant of preset `b2Oe`: an
off-white page canvas with white card surfaces in light mode, and lifted (not pure-black) surfaces with softer text in
dark mode. Hierarchy comes from
tone rather than heavy borders: each list's search toolbar and table share
one borderless card-toned block, with the toolbar and column header forming a
single muted band above zebra-toned rows. Status colors are centralized as
semantic `success`, `warning`, and `destructive` token pairs for light/dark.
Components use semantic utilities only (`bg-background`,
`text-muted-foreground`, `border-border`, …) — never raw palette colors or
hex values. To re-theme, change variable values, not component classes. Add
stock primitives with the shadcn CLI; they land in `src/components/ui/`.
