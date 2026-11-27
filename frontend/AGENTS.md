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
  with a router created over `appRoutes()` from `src/app/router.tsx`;
  `src/app/App.tsx` is the root route element (global
  `Toaster` provider) and `RootLayout` (`src/app/layout/`) is the permanent
  thin frame — `Topbar` + `<Outlet/>` in an `h-dvh` column; it does not scroll
  or pad. Ordinary pages opt into scroll/padding with `PageContainer`;
  full-height views (the session workbench) manage their own layout. Routes:
  `/` redirects to `/workspaces` (index `redirect` loader), `/workspaces`
  loads the workspace collection with its own loader (fresh on every entry),
  `/workspaces/:workspaceId/sessions` is the workspace layout whose
  `sessionsLoader` loads the session list and resolves the URL workspace from
  the same response's `workspaceName` in one request, and
  `/workspaces/:workspaceId/sessions/:sessionId` the session workbench (route
  id `session`, data via `sessionLoader` in
  `features/workbench/overview/sessionLoader.ts`, errors via `SessionWorkbenchErrorBoundary`
  retrying with `useRevalidator`) with the `methods` child route loading its
  report through `methodsLoader` and errors via `MethodsErrorBoundary`;
  `methods` is itself a layout route: its component stays mounted (hidden via
  `hidden={Boolean(methodId)}`) while its `:methodId` child shows the method
  detail (`features/workbench/methods/details/` — `methodLoader`,
  `MethodDetailsSection`, `MethodDetailsErrorBoundary`), so table page/sort
  state survive the detail round trip; bare
  `/workspaces/:workspaceId` and `*`
  render the not-found page. The root route also carries the root
  `ErrorBoundary` (`RootErrorBoundary`) and `HydrateFallback` (`RootFallback`)
  shown while deep-link loaders are pending.
- `src/lib/api/` is the only network layer. `apiFetch` prefixes `VITE_API_BASE_URL` (default `http://localhost:8080`),
  JSON-encodes plain-object bodies, resolves `undefined` for 204, and throws `ApiError` with `code` + `status`. Branch
  on `ApiError.code` (union in `api/types.ts`), never on `message`.
- All initial page data comes from React Router loaders; components read it
  with `useLoaderData`/`useRouteLoaderData`. There is no client-side cache:
  page entries refetch their loaders, mutations revalidate (`useRevalidator().revalidate()`); a layout route already
  matched with
  unchanged params reuses its loader data (e.g. the session list is loaded
  once per workspace visit and reused when returning from the workbench), and
  router initialization happens in `main.tsx`/tests — never at module scope (a module-level `createBrowserRouter` starts
  loading routes at import time).
  - Workspace collection: the `/workspaces` route loader (`features/workspaces/workspacesLoader.ts`) fetches fresh on
    every entry;
    a failure propagates to the route's `WorkspacesErrorBoundary` (Retry
    revalidates; there is no Back action — the list page is the feature
    root). The collection is only fetched by the list page — nested routes
    never call it.
  - `WorkspaceTable` receives successfully loaded workspaces and a
    `refreshing` flag: background revalidation keeps the current rows
    visible and shows a refresh indicator, while loader failures never reach
    it. Navigation to a workspace is a semantic link on the row's workspace
    name (`WorkspaceTableRow`); its dialogs show request errors and mutations
    revalidate.
  - Breadcrumbs are route-driven: every route that appears in the trail
    defines `handle.breadcrumb` (`{label, to?}`) in `src/app/router.tsx`, and
    `RouteBreadcrumb` (`src/app/layout/RouteBreadcrumb.tsx`, rendered by
    `RootLayout`) reads them with `useMatches()`. A function `label` gets the
    matched route's loader data (and returns null to drop the crumb); `to` is
    a route pattern resolved with `generatePath` and becomes a link only for
    ancestors; `preserveSearch` optionally carries the current query string.
    `/workspaces` (`WORKSPACES`), the workspace (name + id), the
    session (its name), and `methods` (`Compiled Methods`) carry metadata;
    index routes, `*` and error-only routes do not.
  - Sessions: the layout route's `sessionsLoader`
    (`features/sessions/sessionsLoader.ts`) loads the session list of the URL
    workspace — no workspace-collection request — and resolves the workspace
    from the same response's `workspaceName`; the index route reads that data
    via `useRouteLoaderData` (no loader of its own, so returning to the list
    from the workbench reuses it). `workspaceName` is null only for unknown
    workspaces; only an
    explicit `WORKSPACE_NOT_FOUND` code (or that null) throws
    `WorkspaceNotFoundError` — malformed ids and server/network failures stay
    retryable `ApiError`s. A list body the frontend
    cannot read stays a retryable error instead.
    Failures throw into
    the sessions feature`s `SessionErrorBoundary` (Retry revalidates, Back goes to
    /workspaces). `SessionsPage` renders the controlled `SessionTable`
    (`sessions`, `refreshing`); `SessionTable` owns filter, status states,
    create/upload/delete dialogs and toasts — no data fetching.
  - The workbench (`features/workbench/overview/SessionWorkbench.tsx`) reads
    its session metadata and parser report from the `session` route loader
    (`features/workbench/overview/sessionLoader.ts`), which fetches only
    `getParserInfo` — the response is a `SessionParseInfo` wrapping the report
    with session metadata (id, name, state, status), so unknown sessions
    surface as `SESSION_NOT_FOUND` in the route error boundary; a
    `REPORT_READ_FAILED` answer becomes the unavailable-report state, not a
    route error. Its workspace breadcrumb name comes from the layout's one
    session-list request, paid on deep links (the whole payload, because the
    API has no single-workspace GET); in-app navigation into a session reuses
    the layout's loader data.
  - Compiled methods: the `methods` layout route runs `methodsLoader`
    (`features/workbench/methods/methodsLoader.ts`) when entered; the report
    is not fetched when opening the workbench overview. `REPORT_READ_FAILED`
    becomes the in-section unavailable panel (retry revalidates); other
    failures throw into `MethodsErrorBoundary` (retry revalidates, back goes
    to the overview). Filtering is **server-side**: `/methods` answers
    `?packageFilter=` (comma tokens, boundary-prefix OR) and `?search=`; the
    token/word state lives in the URL via `useMethodsFilterParams`
    (`features/workbench/methods/hooks/`), so changing filters navigates and
    the loader refetches — never reintroduce a client-side package filter.
    Sorting only is client-side in `useMethodsSort`; pagination (`usePaginatedList`, 100/page) is table-local. The
    detail child's
    `methodLoader` fetches `/methods/{methodId}` with `request.signal`; the
    detail page (`details/MethodDetails.tsx`) is header signature +
    compilation timeline + attempts table, and breadcrumbs are the only way
    back — the `Compiled Methods` crumb links to the section path with
    `preserveSearch`.
  - `request.signal` is passed into every loader API call, so React Router
    aborts interrupted navigations.
- Folder structure: `src/app/` (root, routes, layout, pages), `src/features/{workspaces,sessions,workbench}/`
  (feature code; hooks in each feature's `hooks/`), `src/components/ui/` (**stock shadcn primitives only** —
  safe for `shadcn add` to overwrite), `src/components/common/` (hand-written composites), `src/lib/` (API,
  formatting), `src/hooks/` (generic hooks: `useDialogSubmit`, `useDisclosure`, `useItemDialog`,
  `useTableRowNavigation`, `usePaginatedList`, `useFilter`). The single toast manager is the `toast`
  exported from `components/ui/toast.tsx` — import that one; there is no separate manager module.
- `components/common/dialog/` is the shared dialog kit (`FormDialog` and `DeleteDialog`); file-upload
  inputs are in `components/common/file/`. `FormDialog` composes stock shadcn `DialogContent`/
  `DialogHeader`/`DialogFooter`/`DialogClose` with a built-in error alert and submit/cancel footer. Fields
  in `components/common/fields/` (`TextField`, `TextAreaField`) wrap stock `Field`/`FieldLabel` from
  `ui/field.tsx` and `InputGroup` from `ui/input-group.tsx` (not from `fields/`). Pair dialogs with
  `useDialogSubmit` (in-flight guard, error state, and explicit `keep-open` outcomes for domain-level
  failures). Build new dialogs from these, not from `ui/dialog.tsx` directly. Each data list is one borderless
  `TableCard` block (toolbar + status + table) with shared `table-styles.ts` classes in `components/common/`;
  loader/collection states are local conditionals in the tables and route components (there is no
  `ListStatus` state machine — it was deleted), and hooks return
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
  Compiler/compilation-kind classification is separate: `--compiler-*` tokens in `src/index.css` (hue per family, shared
  tonal ladder) mapped centrally in `src/lib/compiler-colors.ts` — never reuse success/warning/destructive/info/chart
  hues for classification, and never hand-roll classification classes in components. Level (tier) classification follows
  the same pattern: `--level-*` tokens in `src/index.css` mapped centrally in `src/lib/level-colors.ts`.
  Method-signature
  styling (code syntax, neutral) is centralized too: `--sig-*` tokens in `src/index.css` mapped in
  `src/lib/method-signature-colors.ts`.
  `DESIGN.md` (Obsidian Telemetry) and `references/` are superseded history, not the current spec.
- Icons are explicit Lucide React components. Inside `Button`, pass them as children with
  `data-icon="inline-start"`/`"inline-end"`; icon-only buttons need an `aria-label` (a `title` may mirror it
  for the tooltip). Decorative icons should be `aria-hidden`.
- Table row navigation goes through `useTableRowNavigation(destination)`
  (`src/hooks/`) — whole-row click, with guards that ignore clicks starting
  inside `a`/`button` and ignore text selection. `WorkspaceTableRow`/
  `SessionTableRow` keep a semantic link on the name as the row's keyboard
  Tab stop. The methods table is the deliberate exception: its name cell is
  plain text (no button, no aria-label — `MethodNameCell`) and the row click
  is the only affordance; don't re-add a name button there.
- Error copy convention: `Failed to <action>: <message> (HTTP <status>)`, produced by `formatApiRequestError`
  (`@/lib/api/errors`). Timestamp display goes through `formatLocalTimestamp` (`@/lib/format.ts`).

## Tests

- Vitest + jsdom + Testing Library. Timezone is pinned to `America/New_York` in `vite.config.ts`; timestamp tests depend
  on it. The global async-wait budget (`asyncUtilTimeout`) lives in `src/test/setup.ts` — raise it there
  when loader-driven tests start timing out under full-suite load, not per test. A failing set that
  repeats across full runs is a real regression (diagnose it); a varying 1–3-test set that passes
  isolated is the known parallel-worker flake (rerun before diagnosing).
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
