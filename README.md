# JIT Observatory

**JIT Observatory is a Java 17 REST API (Javalin + SQLite) that accepts HotSpot `-XX:+LogCompilation` compilation
logs, parses them with JITWatch 1.7.0, and persists a JSON report plus workspace/session metadata.** A React 19 +
TypeScript + Vite web workbench (`frontend/`) browses the resulting data.

It turns JIT compilation logs into structured, queryable reports so Java developers can investigate which methods were
compiled, how the JIT compiler treated them, and how compilation activity evolved during application execution.

The project uses [JITWatch](https://github.com/AdoptOpenJDK/jitwatch) to parse HotSpot `-XX:+LogCompilation` output and
provides a backend API and web-based workbench for exploring the resulting data.

## Why JIT Observatory?

The JVM continuously profiles and optimizes application code. Methods can move between interpreted execution and
different compilation tiers; compilation can be repeated, invalidated, or affected by runtime conditions.

Although HotSpot exposes much of this activity through compilation logs, understanding those logs directly can be
difficult. JIT Observatory aims to make that runtime behavior easier to inspect and reason about.

The goal is **observability, not automatic optimization**. JIT Observatory does not rewrite application code, benchmark
anything, or make optimization decisions. It presents runtime evidence so developers can understand what the JVM is
doing, investigate performance-related behavior, and evaluate their own code changes.

## Current capabilities

- **Log analysis** — upload and parse HotSpot compilation logs using JITWatch 1.7.0.
- **Parser diagnostics** — inspect JVM and parser metadata, class information, classpath locations, and parsing warnings
  or errors (`ParserInfo`).
- **Method analysis** — explore compiled methods, compilation counts, compiler distribution, compilation levels, OSR
  information, and available compilation metadata.
- **Workspace and session management** — organize multiple log analyses into workspaces and sessions.
- **REST API** — access persisted analysis results through a JSON backend API (`/api`).
- **Web workbench** — browse parser information and compiled-method analysis through a React-based interface
  (`frontend/`).
- **Startup reconciliation** — orphaned `RUNNING` sessions are reconciled to `FAILED` on boot.

## Technology

- **Backend:** Java 17, Javalin 7.2.4 (embedded Jetty), SQLite (xerial JDBC), Liquibase migrations
- **JSON:** Jackson (with JavaTimeModule), Lombok, Logback/SLF4J
- **JIT log parsing:** JITWatch 1.7.0 (local `system`-scope jar, Windows-only)
- **Frontend:** React 19, TypeScript, Vite, React Router (Data Mode), shadcn/ui, Tailwind CSS 4, Vitest
- **Build and testing:** Maven, JUnit 5

JIT Observatory is under active development. Its report model and analysis views are being expanded incrementally to
expose more of the information available in HotSpot compilation logs.

## Quick start

### Prerequisites

- **JDK 17** (set `JAVA_HOME`, e.g. `C:\Users\Alex\.jdks\corretto-17.0.21`; IntelliJ's bundled Maven or a distribution
  under `~/.m2/wrapper/dists` works if `mvn` is not on PATH)
- **Maven** (no `mvnw` is provided)
- **Node.js/npm** (only for the frontend)

### Backend

```bash
# 1. Compile and run the full test suite
mvn -q verify

# 2. Run from the classpath (java -jar will NOT work; the jar has no Main-Class)
mvn -q compile dependency:copy-dependencies -DoutputDirectory=target/deps
java -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer [port] [host]
```

- `lib/*` is required: JITWatch is declared with Maven `system` scope and is not copied into `target/deps`; omitting it
  causes `NoClassDefFoundError` at runtime.
- Positional args are `[port] [host]`; defaults are `8080` and `127.0.0.1`.
- The server creates `data/jit-observ.db` and `data/workspaces/` under the working directory.

Smoke test:

```bash
curl -fsS http://localhost:8080/api/health
curl -fsS http://localhost:8080/api/workspaces
# []
```

### Frontend

```bash
cd frontend
npm install        # package-lock.json is committed
npm run dev        # Vite dev server (default http://localhost:5173)
```

Set `VITE_API_BASE_URL` in `frontend/.env.local` to point at another backend (default `http://localhost:8080`).
See `frontend/README.md` for frontend scripts, structure, and conventions.

### Docker

See `Dockerfile` and `DOCKER.md` (backend) and `frontend/Dockerfile`/`frontend/DOCKER.md` (frontend). The backend image
runs `mvn verify` while building and serves the API on port 8080 with data in the `/app/data` volume:

```bash
docker build -t jit-observ .
docker run -d -p 127.0.0.1:8080:8080 -v jit-observ-data:/app/data jit-observ
```

## Configuration

Parser configuration is **per upload**, sent as three required multipart form fields on
`POST /workspaces/{workspaceId}/sessions`. There is no global `application.properties`; unknown form fields are ignored.

| Field              | Meaning                                                                                                                                                                                                                                                                                                                                       |
|--------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `logFormat`        | Required. Log format key, matched case-insensitively (`hotspot`, `j9`, `graal`). This build registers the HotSpot parser only: an unknown key is `400 INVALID_REQUEST`; a known-but-unregistered key (`j9`, `graal`) fails the parse as `422 INVALID_LOG`.                                                                                    |
| `projectDirectory` | Required. Existing readable project base directory; relative values resolve against the server working directory. Class locations are derived here (`target/classes`, plus `DUMP_LAMBDA_PROXY_CLASS_FILES`/`DUMP_CLASS_FILES` when present); sources at `src/main/java`. A missing/unreadable directory fails the parse as `422 INVALID_LOG`. |
| `jdkHome`          | Required. JDK used for source resolution; relative values resolve against the project directory. A readable `src.zip` is added to source locations. A missing/unreadable `jdkHome` only records a configuration warning and does not fail the parse.                                                                                          |

Error bodies are always exactly `{ "code": "<FROZEN_CODE>", "message": "<human-readable>" }` with a frozen
`ApiErrorCode`.

## API

The HTTP contract is defined in `openapi.yaml` (OpenAPI 3.0.3), which is the authoritative source for all endpoints,
request/response shapes, error codes, and behavior. All paths are under `/api`. UUID path ids are matched
case-insensitively. Session states: `PENDING`, `RUNNING`, `DONE`, `FAILED`. Session status: `OK`, `WARN`, `ERROR`. A
`DONE`/`ERROR` session still has a usable report. DTOs are separate from domain models; repositories/filesystem layout
are never exposed.

Create-and-upload is synchronous: the row is inserted as `RUNNING` in one transaction (creation is the claim), the log
is staged to `java.io.tmpdir/jit-observ-uploads`, parsed, `report.json` is serialized and atomically moved into place,
then the row is updated. Parse failures mark the session `FAILED` and leave it retryable.

## Important notes

- **JITWatch is Windows-only.** `lib/jitwatch-ui-1.7.0-shaded-win-x64.jar` is a `system`-scope jar, so cross-platform
  builds are a known open issue, not something to fix inline.
- **One process at a time.** `ApplicationContext` takes exclusive OS locks on `<database>.lock` and
  `<report-root>/.jit-observ.lock` and fails startup if another instance owns either one. Never point two instances at
  the same `data/` directory.
- **Parsing is serialized process-wide.** JITWatch keeps parser state in static fields, so
  `SessionAnalysis.parse` is `synchronized`; do not parallelize upload parsing.
- **No authentication.** The API has no auth or authorization. Anyone who can reach it can read or delete workspace
  data and upload logs; CORS does not protect against direct HTTP clients. Do not expose it remotely or use it in a
  shared environment until authentication and authorization are implemented.
- **Reports are not migrated.** Unknown JSON properties are ignored on read, but a section a version never wrote stays
  null and its endpoints answer `404 REPORT_READ_FAILED`. A report file larger than 64 MiB is treated as unreadable
  (`422`); the only recovery is to delete the session and re-upload.
- **CORS** allowed origins come from the `jit.observ.cors.allowed-origins` system property or the
  `JIT_OBSERV_CORS_ALLOWED_ORIGINS` environment variable (default `http://localhost:5173` and
  `http://127.0.0.1:5173`).

## Commands

```bash
mvn -q verify                                        # compile + full test suite
mvn -q -Dtest=ApiIntegrationTest test                # one test class
mvn -q -DskipTests compile                           # compile only
```

`mvn verify` is the only quality gate: no formatter, linter, coverage plugin, or CI workflow is configured. Full-suite
output is enormous (`com.observe` is DEBUG in `logback.xml`, Liquibase logs at INFO) — filter or redirect it; the
summary is at the end.

Frontend (in `frontend/`): `npm install`, `npm run dev`, `npm run build`, `npm run lint`, `npm test`; verify in order
lint → typecheck → test.