# AGENTS.md

JIT Observatory frontend: React 19 + TypeScript + Vite SPA for browsing JIT workspaces and sessions. Backend is
separate, at `http://localhost:8080`. `README.md` covers setup/structure at a glance; this file has the details.

## Commands

- `npm install` — `package-lock.json` is committed.
- `npm run dev` — Vite on `0.0.0.0` with `allowedHosts: true`.
- `npm run lint`
- `npx tsc -b` — typecheck only. `npm run build` = `tsc -b && vite build`; it typechecks tests too because
  `tsconfig.app.json` includes all of `src`.
- `npm test` — run all Vitest tests once.
- `npx vitest run src/test/workspace/WorkspaceList.test.tsx` — one file; add `-t "<test name>"` for one test.
- Verify in order: lint → typecheck → test.

## Architecture

- React Router runs in **Data Mode**: `src/main.tsx` mounts `RouterProvider`
  with the router from `src/app/router.tsx` (`createBrowserRouter` over
  `appRoutes()`); `src/app/App.tsx` is the root route element (global
  `Toaster` provider) and `RootLayout` (`src/app/layout/`) is the permanent
  thin frame — `Topbar` + `<Outlet/>` in an `h-dvh` column; it does not scroll
  or pad. Ordinary pages opt into scroll/padding with `PageContainer`;
  full-height views (the session workbench) manage their own layout. Routes:
  `/` redirects to `/workspaces` (index `redirect` loader), `/workspaces`
  renders the list, `/workspaces/:workspaceId/sessions` the sessions page,
  `/workspaces/:workspaceId/sessions/:sessionId` the session workbench (route
  id `session`, data via `sessionLoader` in
  `features/workbench/overview/sessionLoader.ts`, errors via `SessionErrorBoundary`
  retrying with `useRevalidator`), bare `/workspaces/:workspaceId` and `*`
  render the not-found page. The root route also carries the root
  `ErrorBoundary` (`RootErrorBoundary`) and `HydrateFallback` (`RootFallback`)
  shown while deep-link loaders are pending.
- `src/lib/api/` is the only network layer. `apiFetch` prefixes `VITE_API_BASE_URL` (default `http://localhost:8080`),
  JSON-encodes plain-object bodies, resolves `undefined` for 204, and throws `ApiError` with `code` + `status`. Branch
  on `ApiError.code` (union in `api/types.ts`), never on `message`.
- Workspaces come from the API. `WorkspacesProvider` (a pathless route layout) owns the workspace collection and
  the per-workspace session cache; consume it with `useWorkspaces()` from `workspaces-context.ts` (context/hook
  live in `.ts` files so component files only export components). `WorkspaceTable` stays controlled (`workspaces`,
  `onWorkspacesChange`, `loading`, `loadError`, `onRetry`). `WorkspaceLayout` resolves the URL
  `workspaceId` from the collection (unknown id → not-found panel), renders the breadcrumb bar, and passes the
  workspace to nested routes via outlet context (`useWorkspaceOutletContext()`); the breadcrumb's session name
  comes from the session route's loader data (`useSessionRouteData()`), so it reflects exactly the session that
  loaded for the current URL.
- Sessions come only from the backend via `listSessions`. `SessionsPage` renders the controlled `SessionTable`
  (`sessions`, `onSessionsChange`) backed by the provider cache. `SessionTable` owns session-list behavior (load/retry
  via `useSessionLoader`, filter, status states, create/upload/delete dialogs, toasts).
  The workbench (`features/workbench/overview/SessionWorkbench.tsx`) reads its
  session metadata and parser report from the `session` route loader (`features/workbench/overview/sessionLoader.ts`),
  which fetches only
  `getParserInfo` —
  the response is a `SessionParseInfo` wrapping the report with session
  metadata (id, name, state, status), so no session-list request is ever made
  and unknown sessions surface as `SESSION_NOT_FOUND` in the route error
  boundary; a `REPORT_READ_FAILED` answer becomes the unavailable-report state,
  not a route error; it renders views from `features/workbench/overview/views/`;
  the API exposes no raw log contents. Workspace load failure uses the same error-panel pattern.
- Folder structure: `src/app/` (root, routes, layout, pages), `src/features/{workspaces,sessions,workbench}/`
  (feature code; hooks in each feature's `hooks/`), `src/components/ui/` (**stock shadcn primitives only** —
  safe for `shadcn add` to overwrite), `src/components/common/` (hand-written composites), `src/lib/` (API,
  formatting), `src/hooks/` (only the generic `useDialogSubmit`). The single toast manager is the `toast`
  exported from `components/ui/toast.tsx` — import that one; there is no separate manager module.
- `components/common/dialog/` is the shared dialog kit (`FormDialog` and `DeleteDialog`); file-upload
  inputs are in `components/common/file/`. `FormDialog` composes stock shadcn `DialogContent`/
  `DialogHeader`/`DialogFooter`/`DialogClose` with a built-in error alert and submit/cancel footer. Fields
  in `components/common/fields/` (`TextField`, `TextAreaField`) wrap stock `Field`/`FieldLabel` from
  `ui/field.tsx` and `InputGroup` from `ui/input-group.tsx` (not from `fields/`). Pair dialogs with
  `useDialogSubmit` (in-flight guard, error state, and explicit `keep-open` outcomes for domain-level
  failures). Build new dialogs from these, not from `ui/dialog.tsx` directly. List screens share the
  `list-status.ts` state machine + `ListStatus`, and each data list is one borderless `TableCard` block (toolbar +
  status + table) with shared `table-styles.ts` classes in `components/common/`; hooks return
  state, never JSX. `StatusPanel` is the reusable error/empty-result panel.

## Conventions and gotchas

- `@/*` maps to `src/*` (Vite and tsconfig). Same-directory imports use relative paths; cross-directory
  imports use the `@/` alias. Both always carry explicit `.ts`/`.tsx` extensions — match the surrounding
  file instead of stripping them.
- `verbatimModuleSyntax` and `erasableSyntaxOnly` are on: use `import type`, no enums/namespaces/parameter properties.
  Unused locals and parameters fail the build.
- `cn` comes from the `cn` npm package (`import {cn} from "cn"`), not `clsx` — `@/lib/utils.ts` re-exports it
  but nobody imports from there. This differs from stock shadcn.
- The global `<Toaster>` provider is mounted once in `src/app/App.tsx`; import `{toast}` from
  `@/components/ui/toast.tsx` to queue toasts — never mount another provider.
- UI primitives are hand-adapted `@base-ui/react` components, not Radix. `components.json` only configures shadcn
  (`base-nova`); don't paste default shadcn Radix components.
- Styling is Tailwind CSS 4 (CSS-first via `@tailwindcss/vite`, no `tailwind.config.js`) with shadcn
  `base-nova` tokens in `src/index.css` (`@theme inline` maps `--color-*` to the `:root`/`.dark`
  variables). The values are a softened "comfort neutral" variant of preset `b2Oe` (off-white canvas /
  white cards in light, lifted surfaces + softer text in dark) so regions stay layered by tone: canvas
  (`bg-background`) < list blocks/panels (`bg-card`) with toolbar/table-header bands (`bg-muted/50`).
  Data lists are intentionally borderless—no outer border, shadow, or row separators.
  Use semantic shadcn utilities (`bg-background`, `text-muted-foreground`, `border-border`,
  `bg-success/10`, `text-warning`, `bg-destructive/10`, …) and stock spacing/type scales; never raw
  palette colors or hex. Status colors live in the `--success`/`--warning`/`--destructive` token pairs.
  `DESIGN.md` (Obsidian Telemetry) and `references/` are superseded history, not the current spec.
- Icons are explicit Lucide React components. Inside `Button`, pass them as children with
  `data-icon="inline-start"`/`"inline-end"`; icon-only buttons need an `aria-label` (a `title` may mirror it
  for the tooltip). Decorative icons should be `aria-hidden`.
- Error copy convention: `Failed to <action>: <message> (HTTP <status>)`, produced by `formatApiRequestError`
  (`@/lib/api/errors`). Timestamp display goes through `formatLocalTimestamp` (`@/lib/format.ts`).

## Tests

- Vitest + jsdom + Testing Library. Timezone is pinned to `America/New_York` in `vite.config.ts`; timestamp tests depend
  on it.
- Tests stub global `fetch` with `vi.stubGlobal` and assert full URLs/HTTP methods; there are no API module mocks. Reset
  with `vi.unstubAllGlobals()` and `cleanup()` in `afterEach`.
- While a Base UI modal is open it marks outside content `aria-hidden`, so Testing Library role queries cannot see the
  toast. Close the dialog before querying the toast's Retry.
- The sessions page expects its parent to own session state, so tests drive it through a small stateful wrapper.
- Route tests build the app tree with `createMemoryRouter(appRoutes())` (plus a
  test-only probe layout with location/history buttons) and render
  `<RouterProvider router={router}/>`; `src/test/routing.test.tsx`
  covers redirects, loaders, direct URL entry, breadcrumb/back/forward
  navigation, invalid workspaces, route error boundaries and the shared shell.
