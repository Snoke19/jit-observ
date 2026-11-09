# JIT Observatory Frontend — Senior React/TypeScript Audit

- **Repository:** `jit-observ-front`
- **Commit:** `700eff9` (2026-10-23)
- **Audit date:** 2026-10-23
- **Scope:** whole `src/` tree, build/lint/test configuration, `index.html`, `package.json`. Workspace-specific findings
  are marked.
- **Status:** read-only. No source files were changed by this audit.

---

## Part 1 — Method and baseline

### What was inspected

Every file under `src/` (features `workspace/`, `session/`, shared `ui/`, `lib/api/`, `lib/utils`, `App`, `AppShell`),
the tests
under `src/test/`, `index.html`, `eslint.config.js`, `tsconfig*.json`, `vite.config.ts`, `package.json`, and the
conventions in
`AGENTS.md`.

### Verification baseline (re-run for this report)

| Check                    | Command                                           | Result                                                     |
|--------------------------|---------------------------------------------------|------------------------------------------------------------|
| Lint                     | `npm run lint`                                    | clean, no warnings                                         |
| Typecheck                | `npx tsc -b`                                      | passes                                                     |
| Typecheck, strict        | `npx tsc -p tsconfig.app.json --strict --noEmit`  | passes                                                     |
| Typecheck, strict (node) | `npx tsc -p tsconfig.node.json --strict --noEmit` | passes                                                     |
| Tests                    | `npm test`                                        | 11 files, 78 tests passed                                  |
| Build                    | `npm run build`                                   | 411.44 kB JS (119.01 kB gzip), 25.49 kB CSS (6.17 kB gzip) |

The strict-typing results matter: the codebase already survives `strict: true`, so enabling it is a config-only change
(F2),
not a refactor.

### Severity scale

- **High** — user-visible breakage, security exposure, or data loss risk on a normal path.
- **Medium** — wrong behavior or misleading UI on a realistic path; contract violation with the backend.
- **Low** — polish, copy, accessibility detail, or hygiene with small blast radius.

Confidence is stated per finding. Anything requiring profiling, a live backend, or a screen reader is marked as a risk
rather
than a confirmed bug.

---

## Part 2 — Findings index

| ID  | Finding                                                                                               | Severity | Confidence                                                    |
|-----|-------------------------------------------------------------------------------------------------------|----------|---------------------------------------------------------------|
| F1  | Unpinned remote `react-scan` script ships to production                                               | High     | Confirmed                                                     |
| F2  | `strict` is off in both tsconfigs                                                                     | Medium   | Confirmed                                                     |
| F3  | Session dialogs close before the mutation resolves; no in-flight guard                                | Medium   | Confirmed                                                     |
| F4  | Upload stays enabled for `DONE`/`RUNNING`, which the backend rejects with 409                         | Medium   | Confirmed                                                     |
| F5  | A failed upload leaves the row stale as `PENDING`                                                     | Medium   | Confirmed (code + documented backend behavior)                |
| F6  | `FAILED` rows without an `error` string render "Clean compilation log parse"                          | Medium   | Confirmed in render logic; trigger depends on backend payload |
| F7  | API boundary trusts `as T`, accepts unknown error codes, and throws `SyntaxError` on empty 2xx bodies | Medium   | Confirmed                                                     |
| F8  | Shared `Button` icon is not `aria-hidden`, leaking ligature text into accessible names                | Low      | Confirmed                                                     |
| F9  | Session success toasts say "Workspace"                                                                | Low      | Confirmed                                                     |
| F10 | Filter placeholder advertises `state:DONE` syntax the filter does not implement                       | Low      | Confirmed                                                     |
| F11 | Root-level `select-none` blocks copying IDs and error text                                            | Low      | Confirmed                                                     |
| F12 | Runtime dependency `shadcn` and unused `@testing-library/user-event`                                  | Low      | Confirmed                                                     |
| F13 | Sort direction is invisible; table semantics are weakened by `display:flex`                           | Low      | Confirmed (sort) / Medium (table roles)                       |

---

## Part 3 — Correctness, async behavior, data flow

### F3 — Session dialogs close before the mutation resolves

**Severity:** Medium · **Confidence:** Confirmed · **Status:** fixed — both session dialogs now submit through the
shared `useDialogSubmit` guard, so they stay open until the mutation settles.

**Evidence (current code)**

- `src/components/session/dialog/CreateSessionDialog.tsx:34-38` — submit now runs through `useDialogSubmit`
  (`submitting`, a same-tick guard, `onOpenChange(false)` only when the action leaves no error).
- `src/components/session/dialog/DeleteSessionDialog.tsx:34-49` — delegates to the shared
  `DeleteDialog` (`src/components/ui/dialog-form/DeleteConfirmationDialog.tsx:43-56`), which awaits
  `onConfirm` and renders its error inline.
- The parent handlers are genuinely async: `SessionsPage.tsx:132-223` (create + upload) and `:225-239`
  (delete).

**Impact (pre-fix)**

The user gets no busy state at all. Creating a session and uploading in one action can take a while; the dialog is gone
and
the table still shows the old rows, so the only feedback is a toast that arrives later. If the follow-up upload fails,
the
name and selected file are already discarded and the user must redo both. The delete path can also accept two
confirmations
in the same tick before the dialog unmounts (second `DELETE` returns 404 and replaces the success toast with an error).

**The codebase already has the right pattern** — the session flow was the outlier:

- `src/components/ui/dialog-form/DeleteConfirmationDialog.tsx:43-56` — `submitting` from `useDialogSubmit`, refuses
  dismissal while pending, renders `submitError` in the dialog.
- `src/components/ui/dialog-form/useDialogSubmit.ts:43-62` — `guardRef`, `await action()`, and
  `onOpenChange(false)` only when the action left no error.
- Both behaviors are locked in by tests: `WorkspaceDialog.test.tsx:66`, `DeleteWorkspaceDialog.test.tsx:179`.

**Smallest fix**

Mirror the workspace dialogs, no new abstraction:

1. Change both session props to return `Promise<void>`.
2. Add `submitting` state + ref guard in each dialog; disable submit/confirm/cancel and ignore `onOpenChange(false)`
   while
   pending.
3. Close and reset only after the await resolves.

This also gives F5's error path somewhere to render.

**Validation**

Render `SessionsPage`, submit with a `fetch` stub that never resolves, assert the dialog is still open and its
buttons are disabled; then resolve and assert it closes. Repeat for delete, asserting a single `DELETE` call after two
clicks. (The upload path is covered by `WorkspaceSessionsPage.test.tsx`; the delete path still lacks this test.)

---

### F4 — Upload is enabled for states the backend rejects

**Severity:** Medium · **Confidence:** Confirmed

**Evidence**

- `src/components/session/SessionTable.tsx:196-198` — `canUpload` is correctly limited to `PENDING` and `FAILED`.
- `src/components/session/SessionTable.tsx:260` — `disabled={disabled || (!canUpload && !onUploadLog)}`. The parent
  always
  passes `onUploadLog` (`SessionsPage.tsx:285-288`), so the second operand is always false and the button is
  enabled
  for every row, including `DONE` and `RUNNING`.
- `src/components/session/SessionTable.tsx:262-266` — the tooltip even says "Re-upload Compilation Log" for those rows,
  implying a feature the API does not support.
- Backend contract: `src/lib/api/sessions.ts:33-38` — "Accepts PENDING and retryable FAILED sessions; RUNNING/DONE
  answer
  409 SESSION_NOT_PENDING".
- The behavior is locked in by a test: `src/test/workspace/WorkspaceSessionsPage.test.tsx:232-236` asserts the upload
  button
  is **not** disabled for a `DONE` seed (`:42`), after the load completes.

**Impact**

A normal path: user clicks upload on a completed session, picks a file, and gets `Failed to upload log: ... (HTTP 409)`.
Wasted action and a confusing error. The condition also makes the `disabled` prop on the row meaningless for uploads.

**Smallest fix**

```tsx
disabled = {disabled || !canUpload
}
```

and set the tooltip from the same flag (single label). Update the two test assertions that currently encode the bug
(`WorkspaceSessionsPage.test.tsx:232-236`) to expect `true` for `DONE`.

**Validation**

`npx vitest run src/test/workspace/WorkspaceSessionsPage.test.tsx`; add a `RUNNING` row case, which should also be
disabled.

---

### F5 — A failed upload leaves the row stale as `PENDING`

**Severity:** Medium · **Confidence:** Confirmed

**Evidence**

- `src/lib/api/sessions.ts:34-36` documents that a parse failure answers `422 INVALID_LOG` **and marks the session
  FAILED**.
- `src/components/session/SessionsPage.tsx:164-169` and `:217-221` only `setToast(...)` on failure. No refetch,
  no
  local state update.
- The create path at `:184-187` optimistically inserts a `PENDING` row, so after a failed upload the user is left
  looking at
  a row that claims "Awaiting HotSpot compilation log upload..." for a session the server considers `FAILED`.

**Impact**

The table contradicts server state until the page is reloaded. Because F6 also has no `FAILED` diagnostics text, the
user
sees a calm "awaiting upload" row after an explicit parse error. That is the most misleading state combination in the
app.

**Smallest fix**

Reuse the existing reload path: in both upload `catch` blocks, `setReloadToken((token) => token + 1)` after the toast.
The
effect at `:76-104` already owns fetching and abort handling; no new state or refetch helper needed. (If the flash of
`loading` is undesirable, the alternative is mapping the target row to `state: 'FAILED'` locally — slightly more code.)

**Validation**

In `WorkspaceSessionsPage.test.tsx`, stub the upload route with `422 INVALID_LOG`, then assert a second `GET
/api/workspaces/<id>/sessions` happens and the row renders the refreshed state.

---

### F6 — `FAILED` without an error message renders a success message

**Severity:** Medium · **Confidence:** Confirmed in the render path; trigger depends on the backend returning `FAILED`
with
`error: null`

**Evidence**

- `src/components/session/SessionTable.tsx:99-149` — `renderDiagnostics` handles `error`, `warning`, `PENDING`,
  `RUNNING`,
  then unconditionally falls through to "Clean compilation log parse — 0 warnings" (`:144-148`).
- `SessionSummary.error` is nullable (`src/lib/api/types.ts:61`), so `FAILED` + `null` is representable.
- `SessionTable.tsx:51-61` already renders a `FAILED` badge, so the row can show a red state badge next to a "clean
  parse"
  sentence.

**Impact**

A failed session can read as successful in the widest column of the table. Even if the backend usually populates
`error`,
this is a trust-boundary rendering bug: the UI asserts an outcome it has not verified.

**Smallest fix**

Add one branch before the fallback:

```tsx
if (session.state === 'FAILED') {
    return <span className="truncate text-error">Parsing failed — see session details.</span>;
}
```

(Or make the fallback state-dependent instead of a hard-coded success sentence.)

**Validation**

Render `SessionTable` with `{state:'FAILED', error:null, warning:null}` and assert the fallback sentence is absent.

---

## Part 4 — React practice and performance

### Verified strengths

- State ownership is deliberate: `App.tsx:10-15` owns workspaces and `sessionsByWorkspace`; `SessionsPage` is a
  controlled child. No duplicated source of truth beyond the page's fetch.
- `visibleSessions` (`SessionsPage.tsx:106-126`) derives filter + sort in one `useMemo` and never mutates
  `sessions`
  (it copies before sorting at `:120`).
- The load effect (`:76-104`) uses `AbortController` and checks `signal.aborted` in both branches, so a workspace switch
  cannot apply a superseded response. A test covers this (`WorkspaceSessionsPage.test.tsx:239`).
- `workspacesWithCounts` (`App.tsx:17-26`) is memoized and only allocates new objects for workspaces that have sessions.
- Loading, error, and empty states are separated rather than collapsed into one boolean (`SessionsPage.tsx:73-74,
  291-308`).

### No confirmed hot render path

Nothing in this app justifies `React.memo`, `useCallback`, virtualization, or a state library today:

- Tables are small (sessions per workspace) and `SessionTable` is a pure function of props.
- `onSessionsChange={(next) => ...}` in `App.tsx:70` is a new function each render, but no child is memoized, so it
  costs
  nothing. Adding `useCallback` alone would be noise.
- `workspacesWithCounts` recomputes on any session change, but that is one `map` over the workspace list.
- `visibleSessions` re-sorts on every keystroke. That is O (n log n) on a small array; fine for hundreds of rows. Only
  if a
  workspace routinely holds thousands of sessions should this move to a debounced query or virtualization — measure
  first.

The one real performance cost is F1: `react-scan` instruments React at runtime in production.

### Effect-dependency suppression

`SessionsPage.tsx:103-104` disables `react-hooks/exhaustive-deps` to omit `onSessionsChange`. It is safe today
because `App` recreates the callback with stable behavior, and the abort guard prevents stale responses. It is still a
latent trap: if the callback ever captures workspace-specific state, the effect will call a stale closure. A one-line
comment
explaining why it is omitted would be enough; no code change required.

---

## Part 5 — TypeScript and the API boundary

### F2 — `strict` is off in both tsconfigs

**Severity:** Medium · **Confidence:** Confirmed

**Evidence**

- `tsconfig.app.json:22-26` enables `noUnusedLocals`, `noUnusedParameters`, `erasableSyntaxOnly`,
  `noFallthroughCasesInSwitch` — but not `strict`.
- `tsconfig.node.json:16-20` — same omission.
- `tsconfig.json` is only a project reference file; it does not add flags.
- Both projects already compile cleanly under `--strict` (baseline table above).

**Impact**

Without `strictNullChecks`, `null`/`undefined` flow through the API types unchecked. The app currently survives because
the
author wrote defensive code (`?? []`, `?? '—'`), but the compiler is not enforcing it. New code can silently introduce
the
exact class of bug F5/F6 represent (nullable `error`, optional session name) without a build failure.
`strictFunctionTypes`
and `strictPropertyInitialization` are also off.

**Smallest fix**

Add `"strict": true` to both `compilerOptions` blocks. Verified to pass as-is; no code changes needed.

Do **not** bundle `noUncheckedIndexedAccess` into the same change — it was not evaluated here and will likely surface
real
indexing work; treat it as a separate, later decision.

**Validation**

`npx tsc -b` and `npm run build`; the flag change is behavior-neutral at runtime, so no test changes.

---

### F7 — The API boundary makes three unsafe assumptions

**Severity:** Medium · **Confidence:** Confirmed

**Evidence** (`src/lib/api/client.ts`)

1. `:94` — `return (await response.json()) as T;`. A 2xx body that is not JSON throws a raw `SyntaxError` from
   `response.json()`, which is **not** an `ApiError`. Every caller that does `error instanceof ApiError` then falls back
   to
   "Unexpected error" (`SessionsPage.tsx:48-52`), losing the status and the message.
2. `:85` — `code = payload.code;` after only checking `typeof ... === 'string'`. The value is assigned into `ErrorCode`
   without being one of the union members, so `switch (error.code)` branches can silently fall through.
3. `:47-58` — the body classifier treats every non-`FormData`, non-`Blob` object as JSON, including `URLSearchParams`,
   `ArrayBuffer`, and `ReadableStream`. The `as BodyInit` cast hides it. Only `FormData` uploads exist today
   (`sessions.ts:40-47`), so this is a latent trap rather than a live bug.

**Impact**

The documented rule in `AGENTS.md` is "branch on `ApiError.code`, never on `message`". That only holds if `code` is a
real
union member and every failure is an `ApiError`. A proxy returning HTML with 200, or a truncated body, breaks both.

**Smallest fix** (no schema library)

- Wrap the success parse in `try/catch` and rethrow
  `new ApiError('INTERNAL_ERROR', 'Malformed response body', response.status)`.
- Validate `code` against a `Set` of known codes (or use the existing `ErrorCode` list to build an `isErrorCode` guard)
  and
  fall back to `INTERNAL_ERROR`.
- Narrow the JSON branch to `Object.getPrototypeOf(body) === Object.prototype` or check `!ArrayBuffer.isView(body)`.

Shape validation of payloads (`Array.isArray` for `listSessions`) is the next increment; do it per endpoint, not with a
global framework.

**Validation**

Unit-test `apiFetch` with `vi.stubGlobal('fetch')`: (a) 200 + `"not json"` → `ApiError` with status 200; (b) 400 +
`{code:'NOT_A_CODE'}` → `INTERNAL_ERROR`; (c) 204 → `undefined`; (d) `FormData` passes through without a JSON
`Content-Type`. There is currently no `client.test.ts`; this is the cheapest place to add coverage.

---

## Part 6 — Architecture and state ownership

**Verdict: sound for this app's size.** No router, no server-state library, no global store. Feature folders match the
documented structure and the session feature correctly reuses workspace primitives.

Observations (no action required now):

- **Fetch lives in the page, data lives in `App`.** `SessionsPage` calls `listSessions` and pushes results up
  via
  `onSessionsChange`. It works and keeps `App` free of URL knowledge, but it means a page owns a cache it does not own.
  If a
  second consumer of sessions appears (deep link, dashboard), this should move to a `useSessions(workspaceId)` hook in
  `components/session/data/`, matching `useWorkspaceLoader`. Do not do it pre-emptively.
- **Two error formatters.** `SessionsPage.tsx:48-52` (`apiErrorMessage`) duplicates the intent of
  `formatWorkspaceRequestError` used one line below at `:94`. Copy is consistent today, but there are two places to
  update.
  Consolidation is a small follow-up, not a bug.
- **Deletion confirmation is materially stronger for workspaces** (shared dialog with a pending state and error
  rendering)
  than for sessions, which is the root of F3. Aligning them also removes an inconsistency users can feel.
- **`WorkspaceSummary.sessionsCount` is derived in `App`** and passed to the subheader; opening a workspace before its
  sessions load shows the previous count derived from the cached array. Acceptable: the page sets the true list on load.

---

## Part 7 — Testing

**Current state:** 11 files, 78 tests, all green. Tests stub `fetch` (no API mocks) and assert full URLs/methods,
matching
`AGENTS.md`. The workspace flows are well covered, including duplicate-submit and dismissal-while-pending behavior.

**Gaps, in priority order:**

1. **Session mutation behavior is untested.** `src/test/session/SessionDialogs.test.tsx` only checks that the dialogs
   render.
   Nothing covers: single `DELETE` on double-click (F3), 409 handling (F4), or the refetch after a failed upload (F5).
   The upload dialog's pending state is now covered by `WorkspaceSessionsPage.test.tsx`; the workspace equivalents have
   the rest of these tests — copy their shape.
2. **The suite encodes the F4 bug.** `WorkspaceSessionsPage.test.tsx:232-236` asserts upload is enabled for `DONE`. Fix
   the
   assertion with the code, in the same commit.
3. **No `client.test.ts`.** Error-code narrowing, 204 handling, and malformed-response behavior (F7) are untested
   despite
   being the single choke point for all network failure classification.
4. **No render test for absence-of-diagnostics states.** F6 is a pure-function rendering bug; a three-case table test
   would
   have caught it and is cheap to add.
5. **Loading state assertions are thin.** `WorkspaceSessionsPage.test.tsx` covers the disabled-while-loading case, which
   is
   good; there is no test that a failed load hides stale rows (the component currently leaves them visible by design —
   worth pinning either way).

**Not recommended:** snapshot tests of markup, mocking the API modules, or E2E infrastructure. The existing stub-`fetch`
pattern is the right level.

---

## Part 8 — Accessibility, configuration, dependencies

### F8 — `Button` icons leak ligature text into accessible names

**Severity:** Low · **Confidence:** Confirmed

**Evidence:** `src/components/ui/button.tsx:84-88` renders the Material Symbols ligature in a plain `<span>` with no
`aria-hidden`. `:79-80` sets `aria-label` only for icon-only buttons. For a button with both `icon` and children — e.g.
the
Retry button at `SessionsPage.tsx:263-274` — the accessible name becomes "refresh Retry".

**Impact:** Screen readers announce icon names as content on every icon+text button. It is cosmetic for `Retry` and
actively
confusing for ligatures like `add_box`, `delete_forever`, and `open_in_new`.

**Smallest fix:** `<span aria-hidden="true" className="material-symbols-outlined text-[16px]">`. Matches the convention
used
everywhere else in the codebase.

**Validation:** `getByRole('button', {name: 'Retry'})` starts matching strictly; existing `name: '+ New Session'`
queries
keep working because `SessionToolbar` already marks its icon hidden.

### F9 — Session toasts are labelled "Workspace"

**Severity:** Low · **Confidence:** Confirmed

**Evidence:** `src/components/toast/Toast.tsx:44` hard-codes `Workspace`; sessions reuse the component at
`SessionsPage.tsx:159-163, 190-195, 212-216, 232-236`, producing "Workspace my-run.log uploaded and parsed
successfully".

**Impact:** Wrong noun on the primary feedback channel; mildly undermines trust in the confirmation.

**Smallest fix:** Add an optional `subject?: string` to the success variant (default `'Workspace'`) and pass `'Session'`
from
the session page. Four call sites, no new component.

### F10 — Filter placeholder promises syntax that does not exist

**Severity:** Low · **Confidence:** Confirmed

**Evidence:** `SessionToolbar.tsx:51` and `:60` advertise `state:DONE`; the filter at
`SessionsPage.tsx:106-116` is
plain lowercase substring matching. Typing `state:DONE` matches nothing and shows "No sessions found."

**Impact:** Users follow the hint and conclude the filter is broken.

**Smallest fix:** Change the placeholder to what actually works, e.g. `Filter sessions (e.g. done, warn, c2)...`.
Implementing
`field:value` parsing is more code than the feature is worth today.

### F11 — Root-level `select-none` blocks copying

**Severity:** Low · **Confidence:** Confirmed

**Evidence:** `index.html:20` and `src/components/AppShell.tsx:14` apply `select-none` to `<body>` and the app shell.
Button
`select-none` (`button.tsx:9`) is legitimate; the root-level one is not.

**Impact:** Users cannot select session IDs, workspace IDs, file names, or error messages — exactly the text this tool
exists
to inspect and paste into tickets.

**Smallest fix:** Remove `select-none` from both roots. Keep it on buttons and the decorative empty-state artwork
(`SessionEmptyState.tsx:12`).

### F12 — Dependency hygiene

**Severity:** Low · **Confidence:** Confirmed

**Evidence:**

- `package.json:19` — `shadcn` is a runtime `dependency`. It is a CLI/registry tool; nothing imports it at runtime. It
  remains in the production install graph.
- `package.json:24` — `@testing-library/user-event` has zero imports in `src/` (all interactions use `fireEvent`).

**Impact:** Larger installs, slower CI, wider audit surface for packages that never ship. Not a runtime risk by itself.

**Smallest fix:** Remove `shadcn` (invoke via `npx shadcn@<version>` when needed) and `@testing-library/user-event`.
Keep
`cn` — it is genuinely imported at `src/lib/utils.ts:1`.

### F13 — Sort state is invisible; table roles are weakened

**Severity:** Low (sort) / Medium for assistive tech (table roles) · **Confidence:** Confirmed for sort, high for the
`display:flex` semantics caveat

**Evidence:**

- `SessionTable.tsx:166-183` — the sort button never reflects direction; the icon is always `unfold_more`, and the
  `<th>` has
  no `aria-sort`. The parent only flips a boolean (`SessionsPage.tsx:128-129`), so the direction is not even
  available to the table.
- `src/components/ui/table.tsx:8` — `className="flex flex-col"` on the `<table>` element. Browsers drop native table
  semantics when `display` is overridden (this is why `role="table"`/`row`/`cell` are sometimes required); the component
  renders real `<table>/<tr>/<td>` markup otherwise.

**Impact:** Keyboard and screen-reader users cannot tell which direction the list is sorted. Losing table semantics
makes
column relationships unreliable in some browser/AT combinations. Sighted mouse users are unaffected.

**Smallest fix:** Pass `sortAsc` into `SessionTable`, set `aria-sort={sortAsc ? 'ascending' : 'descending'}` on the Name
`<th>`, and swap the icon (`arrow_upward`/`arrow_downward`). For the table, either drop the flex classes from the
`<table>`
and keep grid on rows, or add explicit `role`s to the table parts. Verify with a screen reader or the accessibility tree
inspector before shipping the second part.

---

## F1 — Unpinned remote script in production

**Severity:** High · **Confidence:** Confirmed

**Evidence:** `index.html:17-18`

```html

<script crossOrigin="anonymous" src="//unpkg.com/react-scan/dist/auto.global.js"></script>
```

No version pin, no `integrity` hash, no `referrerpolicy`, loaded for every build including `vite build`. `crossOrigin`
enables CORS but does not verify content. Vite copies `index.html` verbatim, so `dist/index.html` ships this tag
(confirmed
by the build output: `dist/index.html` 1.13 kB contains the script).

**Impact**

- **Supply chain:** unpkg serves whatever `latest` resolves to; a compromised publish executes arbitrary JS in every
  user's
  session with access to the API base URL and all rendered data.
- **Privacy/availability:** a third-party request on app boot; failure or blocking is out of your control (and delays
  `DOMContentLoaded` consumers).
- **Performance:** `react-scan` instruments renders at runtime; it is a development profiler, not a production
  dependency.
- **CSP:** blocks any meaningful `script-src` policy.

**Smallest fix**

Delete the tag. If scan-in-dev is wanted, add `react-scan` as a `devDependency` and import it from `src/main.tsx` behind
`if (import.meta.env.DEV)`. That is three lines and no runtime cost in production.

**Validation**

`npm run build` then grep `dist/index.html` for `unpkg` / `react-scan` → no matches. `npm run dev` still loads the
scanner if
the dev-only import is added. Optionally add a CSP `meta`/header now that the page has no third-party scripts except
Google
Fonts.

---

## Prioritized plan

### Do first (one small PR each, all low-risk)

1. **F1** — remove the remote script. Highest risk, smallest diff.
2. **F4** — fix the upload condition and its two test assertions.
3. **F3** — port the workspace dialog pending/guard pattern to both session dialogs.
4. **F5 + F6** — refresh the row after a failed upload and stop rendering "clean parse" for `FAILED`/unknown states.

### Then

5. **F2** — `"strict": true` in both tsconfigs (verified passing).
6. **F7** — wrap the success parse, validate `code`, narrow JSON bodies; add `client.test.ts`.
7. **F8, F9, F10** — one-line copy/markup corrections; can ship together.

### When convenient

8. **F11** — remove root `select-none`.
9. **F12** — drop `shadcn` and `@testing-library/user-event`.
10. **F13** — expose sort state; verify table semantics in the accessibility tree.

### Explicitly not recommended

- Router, Redux/Zustand/React Query, animation or form libraries.
- Zod or any schema framework for these four endpoints; hand-written guards suffice.
- `React.memo`/`useCallback` sweeps or list virtualization without a Profiler trace.
- Rewriting `Toast` into a generic notification system; one optional label is enough.
- Tightening `noUncheckedIndexedAccess` in the same PR as `strict` — evaluate separately.

---

## Limitations of this audit

- No live backend: API behavior is taken from the documented contracts in `src/lib/api/*.ts`, not observed responses.
- No React DevTools Profiler run: performance statements are static-analysis based; no re-render counts were measured.
- No screen reader or automated a11y run: accessibility findings are code-level (attributes, labels, semantics), and the
  `display:flex` table-semantics caveat should be confirmed in the target browser.
- No browser E2E: the upload/delete race windows (F3) are reasoned from code and existing tests, not reproduced
  manually.
- Tests and tests-only code were reviewed for coverage, not for their own quality.
