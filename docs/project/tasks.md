# JIT-Observe Task Snapshot

**Source:** Notion database [JIT-Observe Tasks](https://app.notion.com/p/09fe49aae08a434d978610073dfea78e?pvs=204)  
**Exported:** 2026-12-20  
**Records:** 23

This file preserves a snapshot of the task database's titles, descriptions, priorities, and statuses. The Notion database showed all 23 records as **Not started** at export time. GitHub Issues are the active task tracker; issue state may subsequently differ from this snapshot.

## Tasks

| GitHub issue | Task | Priority | Notion status |
| --- | --- | --- | --- |
| [#24](https://github.com/Snoke19/jit-observ/issues/24) | Make JITWatch timestamp parsing independent of the machine locale | — | Not started |
| [#25](https://github.com/Snoke19/jit-observ/issues/25) | Audit HotSpot compiler and compilation-kind coverage across JDK versions | Medium | Not started |
| [#26](https://github.com/Snoke19/jit-observ/issues/26) | Centralize input validation and JSON report serialization | High | Not started |
| [#27](https://github.com/Snoke19/jit-observ/issues/27) | Load application properties from classpath resources | Medium | Not started |
| [#28](https://github.com/Snoke19/jit-observ/issues/28) | Configure persistent local application data directory on Windows | Medium | Not started |
| [#29](https://github.com/Snoke19/jit-observ/issues/29) | Make concurrent upload ownership test deterministic | Medium | Not started |
| [#30](https://github.com/Snoke19/jit-observ/issues/30) | Validate upload target before parsing multipart content | Medium | Not started |
| [#31](https://github.com/Snoke19/jit-observ/issues/31) | Remove or integrate unused persistence and file-store helpers | Low | Not started |
| [#32](https://github.com/Snoke19/jit-observ/issues/32) | Correct the server startup URL in logs | Low | Not started |
| [#33](https://github.com/Snoke19/jit-observ/issues/33) | Avoid loading all session metadata during upload validation | Medium | Not started |
| [#34](https://github.com/Snoke19/jit-observ/issues/34) | Replace the one-file Commons Configuration adapter if Properties is sufficient | Low | Not started |
| [#35](https://github.com/Snoke19/jit-observ/issues/35) | Bound concurrent log uploads and parser staging | Low | Not started |
| [#36](https://github.com/Snoke19/jit-observ/issues/36) | Preserve database errors when creating a session | Medium | Not started |
| [#37](https://github.com/Snoke19/jit-observ/issues/37) | Use SQL aggregation for workspace session counts | Medium | Not started |
| [#38](https://github.com/Snoke19/jit-observ/issues/38) | Review and improve Java backend configuration properties | Medium | Not started |
| [#39](https://github.com/Snoke19/jit-observ/issues/39) | Audit storage locations for parsed files and generated reports | Medium | Not started |
| [#40](https://github.com/Snoke19/jit-observ/issues/40) | Implement Compilation Journey for method compilation evolution | — | Not started |
| [#41](https://github.com/Snoke19/jit-observ/issues/41) | Improve data fetching and handling; avoid retaining too much data in memory | — | Not started |
| [#42](https://github.com/Snoke19/jit-observ/issues/42) | Review API fetch logic, abort signals, and best practices | — | Not started |
| [#43](https://github.com/Snoke19/jit-observ/issues/43) | Add server-side validation for uploaded log files | — | Not started |
| [#44](https://github.com/Snoke19/jit-observ/issues/44) | Add server-side session filtering by name | Low | Not started |
| [#45](https://github.com/Snoke19/jit-observ/issues/45) | Improve HTTP Error Responses | Low | Not started |
| [#46](https://github.com/Snoke19/jit-observ/issues/46) | Make workspace deletion atomic across sessions and saved reports | Low | Not started |

## Source descriptions

- **#24:** Parse HotSpot LogCompilation timestamps consistently regardless of the JVM default locale, without changing `parseLocaleSafeDouble()` behavior for unrelated callers.
- **#25:** Research real compiler identities and `compile_kind` values across supported JDK versions; identify gaps in the backend/frontend model and JITWatch ingestion path.
- **#26:** Centralize uploaded-log validation and AnalysisReport JSON serialization. Replace Java native serialization with Jackson and move relevant limits/settings into application properties.
- **#27:** Load application properties from classpath resources through a centralized configuration loader with typed values, defaults, and startup validation.
- **#28:** Use a stable per-user Windows data directory for SQLite, session reports, logs, and the application lock; avoid temporary or project-relative storage in installed builds.
- **#29:** Make the concurrent upload ownership test deterministic by ensuring the second request observes the first upload's RUNNING state before releasing the first request.
- **#30:** Reject invalid workspace/session upload targets before multipart content is parsed or staged, while retaining service-level validation and atomic state claiming.
- **#31:** Review unused persistence/file-store helpers and either integrate those needed by a concrete workflow or remove dead abstractions and supporting tests.
- **#32:** Correct the startup log URL to use HTTP because the server does not configure TLS.
- **#33:** Replace full workspace/session materialization during upload validation with a lightweight existence check or query-first approach.
- **#34:** Evaluate replacing the single properties-file Commons Configuration adapter with `java.util.Properties` and simple list parsing.
- **#35:** Bound in-flight log uploads so concurrent multipart requests cannot multiply temporary disk usage without limit; keep JITWatch parsing serialized unless shared-state safety is proven.
- **#36:** Report only missing-workspace/foreign-key failures as WORKSPACE_NOT_FOUND; preserve unrelated SQLite and persistence failures as server-side storage errors.
- **#37:** Retrieve workspace session counts using SQL aggregation rather than loading every SessionInfo and counting in Java.
- **#38:** Review how backend configuration properties are defined, loaded, validated, organized, and consumed; improve only where justified.
- **#39:** Trace storage locations for uploaded logs, parser outputs, and generated reports; classify temporary, persistent, and runtime working-directory data.
- **#40:** Build a method-centric chronological view of HotSpot compilation history, including attempts, C1/C2 transitions, optimization decisions, deoptimizations, and recompilations.
- **#41:** Improve data fetching/handling to avoid retaining unnecessarily large amounts of data in memory.
- **#42:** Review API fetch logic, abort-signal handling, and frontend request best practices.
- **#43:** Add server-side validation for uploaded JIT log files.
- **#44:** Add server-side session filtering by name.
- **#45:** Provide consistent, predictable HTTP error responses; centralize exception handling and map application/repository errors to appropriate status codes without exposing internal details.
- **#46:** Make workspace deletion atomic across sessions and saved reports so failures roll back rather than leaving partially deleted state.

## Tracking

Use [GitHub Issues](https://github.com/Snoke19/jit-observ/issues) for current status, discussion, and implementation progress. This Markdown file is an export snapshot, not a second task-management system.
