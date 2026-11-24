# JIT Observatory

**JIT Observatory** is a Java/JVM developer tool for collecting, parsing, persisting, and exposing **HotSpot JIT
compilation-log data**.

The current release target is **0.0.1-alpha**.

The current application is a **Javalin REST API**. It accepts HotSpot `-XX:+LogCompilation` logs, parses them with
**JITWatch 1.7.0**, builds a structured report, stores workspace/session metadata in **SQLite**, and persists the report
using **Java object serialization** (`ObjectOutputStream`).

The project is an observability tool, not an optimizer: it records JVM/JIT evidence so developers can inspect behavior
and benchmark changes themselves.

## Current scope

The current report implementation is intentionally focused on the **parser/report metadata layer**. The persisted report
currently contains `ParserInfo`, including:

- uploaded log display name;
- reconstructed VM command when available;
- JDK major version;
- log base timestamp;
- classes resolved by JITWatch;
- parsed classpath locations;
- parse errors and parser messages;
- hidden-class warnings;
- HotSpot split-log header information;
- header, class-loader, compilation, and assembly line counts.

It also contains a **compiled-methods section** (`CompiledMethodsInfo`): aggregate compilation statistics (per-compiler,
OSR, native sizes, dropped compilations) plus every method with at least one compilation record, each carrying its
compilation attempts with inlining and lifecycle (invalidation/deopt/trap) views. It is served through the
`/methods` endpoint described below.

The report model is designed to grow with additional JIT-specific sections later. Reports are persisted as Java object
graphs using native Java serialization.

## Architecture

```
HotSpot JVM
    |
    | -XX:+LogCompilation
    v
HotSpot compilation log
    |
    v
JIT Observatory
    |
    +---- JITWatch 1.7.0
    +---- parser / report model
    |
    +----------------------+
    |                      |
    v                      v
 SQLite                report.json
 metadata              report snapshot
    |                      |
    +----------+-----------+
               |
               v
         Javalin REST API
               |
               v
             frontend (see frontend/)
```

The application separates HTTP handling, application logic, analysis/report construction, and persistence.

## Request flow

Session creation and log upload are a single synchronous request:

```
HTTP multipart upload (log + optional name)
        |
        v
SessionController
        |
        v
SessionService
        |
        +---- insert session row as RUNNING (single transaction)
        |
        +---- stage uploaded log in temporary file
        |
        +---- parse with JITWatch
        |
        +---- build AnalysisReport / ParserInfo
        |
        +---- serialize report to Java object file
        |
        +---- persist report file (atomic rename where supported)
        |
        +---- update SQLite session metadata
        |
        v
HTTP response
```

There is currently **no background worker, queue, or polling protocol**.

## Workspace and session model

The HTTP application organizes persisted data as:

```
Workspace
 └── Session
      └── report.json
```

Session lifecycle:

```
create-and-upload ──> RUNNING ──> DONE
                          |
                          └──────> FAILED
```

Supported states are:

| State     | Meaning                                                                       |
|-----------|-------------------------------------------------------------------------------|
| `PENDING` | Kept for legacy rows created by the old two-step flow; no longer produced.    |
| `RUNNING` | The row is created directly as `RUNNING` — creation is the claim.             |
| `DONE`    | Log was parsed and the report was persisted. `status` may be `OK`, `WARN`, or |
|           | `ERROR` (parser reported recoverable errors; the report is still available).  |
| `FAILED`  | The parse/upload failed; `status` is always `ERROR` in this state. Retry by   |
|           | creating a new session with a new upload request.                             |

Every request creates its own session, so there is no claim race and no `409` path. A
session left `RUNNING` by a crash is marked `FAILED` during startup reconciliation.

## REST API

The API is implemented with **Javalin 7.2.4**.

| Method   | Endpoint                                                         | Purpose                                                |
|----------|------------------------------------------------------------------|--------------------------------------------------------|
| `GET`    | `/api/workspaces`                                                | List workspaces (sorted by `createdAt`, then `id`)     |
| `POST`   | `/api/workspaces`                                                | Create a workspace                                     |
| `PUT`    | `/api/workspaces/{id}`                                           | Update a workspace                                     |
| `DELETE` | `/api/workspaces/{id}`                                           | Delete a workspace and its sessions                    |
| `POST`   | `/api/workspaces/{workspaceId}/sessions`                         | Create a session and upload/parse a log in one request |
| `GET`    | `/api/workspaces/{workspaceId}/sessions`                         | List sessions (sorted by `createdAt`)                  |
| `DELETE` | `/api/workspaces/{workspaceId}/sessions/{sessionId}`             | Delete a session                                       |
| `GET`    | `/api/workspaces/{workspaceId}/sessions/{sessionId}/parser-info` | Read the persisted `ParserInfo` report                 |
| `GET`    | `/api/workspaces/{workspaceId}/sessions/{sessionId}/methods`     | Read the compiled-methods analysis of the report       |
| `GET`    | `/api/health`                                                    | Health/readiness endpoint                              |

There is no single-session GET endpoint. Use the session list for stored session summaries;
session creation returns the full session details.

`GET /api/workspaces/{workspaceId}/sessions` returns a `{workspaceName, sessions}` object:
the workspace's name (never `null` for an existing workspace, even an empty one) plus
lightweight session summaries. An unknown but well-formed workspace returns `200` with an
empty array and a `null` name instead of `404`; session lookup is scoped to the owning
workspace for parser-info, methods, and deletion, and cross-workspace access returns `404`.

All path ids (workspace and session) are matched case-insensitively. Malformed ids answer
`400 INVALID_REQUEST` before any database lookup.

### Response shapes

Workspace create, list, and update return a `WorkspaceSummary` object:

| Field          | Type    | Notes                                                            |
|----------------|---------|------------------------------------------------------------------|
| `id`           | string  | Server-generated UUID                                            |
| `name`         | string  | Trimmed workspace name                                           |
| `description`  | string  | Optional; `null` when not provided                               |
| `createdAt`    | string  | ISO-8601 instant; immutable after creation                       |
| `sessionCount` | integer | Current number of sessions in the workspace (all states counted) |

Session creation returns a full `Session` object:

| Field         | Type    | Notes                                                            |
|---------------|---------|------------------------------------------------------------------|
| `id`          | string  | Server-generated UUID                                            |
| `name`        | string  | Session display name supplied at upload                          |
| `workspaceId` | string  | Owning workspace UUID                                            |
| `state`       | string  | `RUNNING`, `DONE`, or `FAILED` (`PENDING` only on legacy rows)   |
| `status`      | string  | `OK`, `WARN`, `ERROR`; `null` while `RUNNING`                    |
| `createdAt`   | string  | ISO-8601 instant; never changes after creation                   |
| `reportSize`  | integer | Bytes of the last persisted report; `null` until a report exists |
| `done`        | boolean | `true` only when `state == DONE`                                 |

Session list returns an object with the workspace's `workspaceName` and a `sessions`
array of lightweight `SessionSummary` objects (only `id`, `name`, `state`, and `status`).

### Parser-info contract

`GET /api/workspaces/{workspaceId}/sessions/{sessionId}/parser-info` returns
only the `ParserInfo` section of the persisted report; the rest of the report
model is not exposed over HTTP. Lookup is scoped to the owning workspace.

It answers:

- `400 INVALID_REQUEST` when either path id is malformed;
- `404 SESSION_NOT_FOUND` when the session does not exist or belongs to another
  workspace;
- `404 REPORT_READ_FAILED` when the session exists but is not `DONE` (`PENDING`,
  `RUNNING`, or `FAILED`), has no report file on disk, or the readable report
  has no parser-info section;
- `422 REPORT_READ_FAILED` when a report file exists but cannot be read or
  deserialized.

Reports are opaque Java object files and are not migrated: the only supported
recovery for an unreadable report is to delete the session and re-upload the
source log.

### Compiled-methods contract

`GET /api/workspaces/{workspaceId}/sessions/{sessionId}/methods` returns the
compiled-methods section of the persisted report: aggregate compilation
statistics (per-compiler counts, OSR, native sizes, dropped compilations) plus
every method with at least one compilation record, each carrying its attempts
with inlining and lifecycle (invalidation/deopt/trap) views. All timestamps
inside the report are log-relative (JVM uptime seconds), not wall-clock
instants. Lookup is scoped to the owning workspace.

It answers:

- `400 INVALID_REQUEST` when either path id is malformed;
- `404 SESSION_NOT_FOUND` when the session does not exist or belongs to another
  workspace;
- `404 REPORT_READ_FAILED` when the session exists but is not `DONE` (`PENDING`,
  `RUNNING`, or `FAILED`), has no report file on disk, or the readable report
  has no compiled-methods section (reports persisted before this section
  existed);
- `422 REPORT_READ_FAILED` when a report file exists but cannot be read or
  deserialized.

The same recovery rule as parser-info applies: delete the session and re-upload
the source log.

The authoritative API contract is [openapi.yaml](openapi.yaml).

### Upload contract

The create-and-upload endpoint expects a `multipart/form-data` request containing a required
`log` file part and a required `name` text part.

Successful processing:

1. insert the session row as `RUNNING` in a single transaction (creation is the claim);
2. stage the uploaded log in a temporary file;
3. parse it with JITWatch;
4. build the report;
5. serialize the report to a `report.json` file using Java object serialization;
6. persist the report using an atomic rename where supported (plain replace otherwise);
7. update the session metadata/state;
8. return the completed session with HTTP `201`.

A successful upload can still carry `status: ERROR` with `state: DONE` when the
parser reported recoverable errors; the report is available and the response is
not an error.

Parsing is serialized process-wide because JITWatch 1.7 keeps parser state in static
fields. Each concurrent request stages its own parser temp copy while it waits for its
turn, so size temp storage for one copy per concurrent request; Jetty's multipart cache
holds one file per concurrent request as well.

A parse failure returns HTTP `422 INVALID_LOG`; a staging or report-write storage failure returns
HTTP `500 STORAGE_ERROR`. The session is marked `FAILED` in both cases. A retry means sending
a new create-and-upload request, which creates a new session.

The session name comes from the required `name` form field, which must be non-blank and at
most 100 characters. Server-local filesystem paths are not exposed through the API.

### Workspace ownership

Nested session operations are always scoped to the workspace in the URL.

A session belonging to workspace A cannot be accessed through workspace B's URL. Cross-workspace access returns `404`.

This applies to session deletion, parser-info retrieval, and methods retrieval.

### Validation

Current API validation includes:

- workspace names are trimmed and must be non-blank;
- workspace names are limited to 128 characters;
- workspace names are unique by exact trimmed value (case-sensitive, no case folding);
- workspace descriptions are optional and limited to 1024 characters;
- `PUT /api/workspaces/{id}` is a full replacement: an omitted or null `description`
  clears the stored value, and `id` and `createdAt` are immutable;
- session create-and-upload returns `404 WORKSPACE_NOT_FOUND` when the workspace does not exist;
- the upload `name` part is required, must be non-blank, and is limited to 100 characters;
- upload filenames are limited to 255 characters and must not contain control characters;
  a missing or blank filename is accepted;
- UUID path ids are matched case-insensitively;
- malformed path identifiers result in `400 INVALID_REQUEST`;
- the multipart request must contain the `log` part; a missing part, malformed multipart
  body, or missing boundary answers `400 INVALID_REQUEST`;
- workspace create/update answer `409 WORKSPACE_NAME_CONFLICT` when the trimmed name
  already exists.

### CORS

Every path also accepts `OPTIONS` (preflight) and answers `204` with no body.
CORS headers are only sent for an allowed origin. Allowed origins come from the
`jit.observ.cors.allowed-origins` system property or the
`JIT_OBSERV_CORS_ALLOWED_ORIGINS` environment variable (comma-separated,
default `http://localhost:5173` and `http://127.0.0.1:5173`).

### Request correlation

Every request carries a correlation identifier in the `X-Request-ID` response header.
If the client sends `X-Request-ID` in the request, that value is honored and echoed
back; otherwise the server generates a UUID.

The identifier, along with `workspaceId` and `sessionId` (when present in the URL),
is attached to the SLF4J MDC so every log line for the request includes them.
A completion line is logged at `DEBUG` for 2xx/3xx, `WARN` for 4xx, and `ERROR` for 5xx.

### Graceful shutdown

On shutdown, the server delegates to Jetty's `GracefulHandler`: in-flight requests
are allowed to complete within a 30-second window before the server stops accepting
new connections. A JVM shutdown hook stops the Javalin app and releases the database
and filesystem locks.

### Error contract

Errors use a stable machine-readable body:

```json
{
  "code": "SESSION_NOT_FOUND",
  "message": "Session not found"
}
```

Frontend code should classify failures by `code`, not by parsing `message`.

Current error codes:

- `WORKSPACE_NOT_FOUND`
- `SESSION_NOT_FOUND`
- `SESSION_NOT_PENDING` (reserved; not currently emitted)
- `INVALID_REQUEST`
- `PAYLOAD_TOO_LARGE`
- `INVALID_LOG`
- `REPORT_READ_FAILED`
- `STORAGE_ERROR`
- `WORKSPACE_NAME_CONFLICT`
- `INTERNAL_ERROR`

## HTTP limits

The server applies explicit request and multipart limits because HotSpot logs can become large.

| Setting                                |   Limit |
|----------------------------------------|--------:|
| Maximum body read via Javalin `body()` | 256 MiB |
| Maximum multipart request              | 100 MiB |
| Maximum individual uploaded file       | 100 MiB |
| Maximum in-memory multipart part       |  10 MiB |

The 256 MiB setting limits Javalin buffered `body()` reads, not multipart
streaming; Jetty enforces the multipart limits independently. The 100 MiB
request limit includes all parts, boundaries and headers; therefore even a
single file cannot reach its individual 100 MiB limit in a valid request. Logs
at or above 100 MiB are not supported by this endpoint. Multipart parsing occurs
before the session is created; exceeding a multipart size limit returns HTTP
413 with code `PAYLOAD_TOO_LARGE`. A malformed multipart body or a missing
boundary returns HTTP 400 with code `INVALID_REQUEST`. The 100 MiB limit is retained pending product
sizing guidance; allow for the multipart cache, a second staged copy, parser memory and concurrent
uploads when sizing temporary disk and heap.

Jetty's multipart cache and staged parser inputs use `jit-observ-uploads` under
`java.io.tmpdir`, not the persistent report store. Normal request completion
removes these files, but crashes can leave sensitive logs behind. Stop **all**
instances sharing that directory before removing abandoned files from it;
startup does not automatically sweep it because another instance may be using
it. Provision and monitor temporary disk accordingly. Container temporary
storage may be ephemeral; the `/app/data` volume only persists metadata and
reports. On Windows, open handles may prevent deletion; resolve the handle and
retry cleanup after stopping all instances.

## Persistence

### SQLite

SQLite stores application metadata, including:

- workspaces;
- sessions;
- workspace/session ownership;
- session state and status;
- timestamps;
- persisted report size.

The default database path is:

```
data/jit-observ.db
```

The schema is managed with **Liquibase 5.0.4**.

### SQLite configuration

Every connection is configured with the following PRAGMAs:

| PRAGMA         | Value     | Purpose                                                          |
|----------------|-----------|------------------------------------------------------------------|
| `journal_mode` | `WAL`     | Write-ahead logging for better concurrent read/write performance |
| `foreign_keys` | `ON`      | Enforce referential integrity (e.g., cascade delete)             |
| `busy_timeout` | `5000` ms | Wait up to 5 seconds before returning `SQLITE_BUSY`              |
| `synchronous`  | `NORMAL`  | Balance between safety and performance                           |

Transactions use `BEGIN IMMEDIATE` (configured via the JDBC driver property
`transaction_mode=IMMEDIATE`), so a transaction takes the write lock when it
starts and avoids `SQLITE_BUSY` when it upgrades from a read to a write.

### Transactions

Services mark transaction boundaries explicitly through `com.observe.shared.transaction.TransactionManager`:

```java
transactionManager.executeWithoutResult(() -> workspaceRepository.deleteById(workspaceId));
```

- Work runs on one SQLite connection. Commit happens when the work returns normally, and rollback when it throws.
- Repositories and services never open or commit connections. The JDBC template uses the connection of the current
  transaction automatically.
- Propagation is `REQUIRED` only. Nested work joins the active transaction. If nested work fails, the transaction is
  marked rollback-only, so it cannot commit even if the caller catches the failure.
- Filesystem work never runs inside a transaction.

### Filesystem

Large report payloads are stored outside SQLite.

The default report root is:

```
data/workspaces/
```

Each session owns its report data below that root. The exact filesystem layout is an internal implementation detail and
is not part of the public API.

Session identifiers are validated before being used as filesystem path components, and persisted report writes use a
temporary file followed by an atomic move where supported.

### Report serialization

Each session's report is stored as `report.json` inside the session directory. The file contains the
`AnalysisReport` Java object graph written with `ObjectOutputStream` and read back with `ObjectInputStream`; there is no
intermediate JSON, XML, or schema mapping.

The application is in alpha, so the serialized layout is an internal implementation detail: report files are not
migrated, and a file from a different build may fail to load or may load with newly added fields at their defaults.
Deleting a session's report and re-uploading the source log is the only supported recovery for an unreadable file.

## Persistence failure and recovery semantics

SQLite and the filesystem do not participate in one ACID transaction, so the application defines explicit ordering and
recovery behavior.

### Upload

```
parse
  |
write temporary report
  |
atomic rename where supported
  |
update session metadata
  |
DONE
```

If report serialization/storage fails, the session is marked `FAILED` and best-effort cleanup removes the session's
report data.

### Delete

Session deletion removes the database row first and then performs best-effort filesystem cleanup of the session's
report data. A missing or foreign session answers `404 SESSION_NOT_FOUND`; a filesystem cleanup failure is logged but
does not change the `204` response.

Workspace deletion reads the workspace's session IDs and deletes the workspace row in one SQLite transaction, cascading
to all of its session rows. Session report files are removed only after that transaction commits, using best-effort
filesystem cleanup. A missing workspace answers `404 WORKSPACE_NOT_FOUND`; a failed delete rolls back and leaves the
files in place. Cleanup failures are logged but do not change the `204` response.

### Startup reconciliation

The server runs startup reconciliation against SQLite session metadata and report storage before it starts listening.

Only one server process may use a database/report-root pair at a time. The database file and the report root each hold
an
exclusive OS lock for the process lifetime: `<database>.lock` next to the database and `.jit-observ.lock` inside the
report root. Startup fails if another process already owns either lock, and also when the filesystem cannot take a lock
at all (some network shares). This keeps reconciliation from marking an active
process's sessions failed or deleting their reports, and keeps two processes from migrating or writing the same SQLite
database.

Reconciliation detects inconsistencies such as:

- missing report files;
- invalid/corrupt persisted reports;
- temporary report files;
- orphaned report data.

A `DONE` session whose report file is missing or unreadable is demoted to `FAILED` with `status: ERROR`; a `DONE`
session with a valid report is left untouched.

If reconciliation itself encounters an unexpected runtime failure, the server logs the failure and continues startup
with the state unreconciled.

## Health and readiness

`GET /api/health` reports:

- overall status;
- database status;
- report-storage status.

The server performs database initialization/migrations and attempts startup reconciliation before listening.

A healthy response is:

```json
{
  "status": "UP",
  "database": "UP",
  "storage": "UP"
}
```

A degraded response uses HTTP `503`.

## HTTP server

The server entry point is:

```
com.observe.ApiServer
```

Default bare-metal configuration:

- host: `127.0.0.1`;
- port: `8080`;
- database: `data/jit-observ.db`;
- report root: `data/workspaces/`.

The host and port can be supplied as positional arguments. Build the dependency
classpath first, then start the server:

```bash
mvn -q compile dependency:copy-dependencies -DoutputDirectory=target/deps
java -cp "target/classes:target/deps/*:lib/*" com.observe.ApiServer 8080 127.0.0.1
```

On Windows, use `;` as the classpath separator instead of `:`:

```powershell
java -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer 8080 127.0.0.1
```

`lib/*` is required: JITWatch is a `system`-scope dependency, and
`dependency:copy-dependencies` does not copy system-scope jars into `target/deps`.

Javalin uses embedded Jetty; no external application server is required.

### Docker

The repository contains a multi-stage Docker build.

The container:

- builds and verifies the application with Java 17/Maven;
- runs the application as `com.observe.ApiServer`;
- exposes port `8080`;
- stores application data under `/app/data`;
- binds to `0.0.0.0` inside the container.

Example:

```bash
docker build -t jit-observ .
docker run -d --name jit-observ -p 127.0.0.1:8080:8080 -v jit-observ-data:/app/data jit-observ
```

The API has **no authentication or authorization**: anyone who can reach it can read and delete
workspace data or upload logs. CORS controls browser access, not direct HTTP requests, and is not an
access control. The example publishes port 8080 on host loopback for local use; local processes and
other clients with network access to the container may still reach it. Do not expose the service on a
network or use it in a shared environment until authentication and authorization are in place.

The entry point binds `0.0.0.0` inside the container so Docker can route traffic to it. This does not
limit the host-side published port: use `127.0.0.1:8080:8080`, not `8080:8080`. Bare-metal execution
defaults to loopback.

## Configuration

`application.properties` holds application-level settings only (storage, database, server).
Parsing is configured **per request**: the upload endpoint accepts optional multipart form
fields — `logFormat`, `projectDirectory`, `classLocations`, `sourceLocations`,
`artifactsDirectory`, `includeJdkSources`, `jdkHome` — alongside the `log` file and `name`
parts. Omitted fields
mean "use the defaults": the staged log's directory as project/artifact base, no
class/source resolution (sessions parse with a WARN), and JDK sources resolved from the
running JVM's `java.home`.

| Field                | Description                                                                                                | Default (when omitted)    |
|----------------------|------------------------------------------------------------------------------------------------------------|---------------------------|
| `logFormat`          | Log format used to parse the log (unknown keys → 400; known-but-unregistered keys, e.g. `j9`, → 422)       | `hotspot`                 |
| `projectDirectory`   | Base directory relative config paths resolve against                                                       | staged log's directory    |
| `classLocations`     | Directories or JAR/ZIP archives for bytecode resolution; repeated fields or a single comma-separated value | none                      |
| `sourceLocations`    | Directories or JAR/ZIP archives for source lookup                                                          | none                      |
| `artifactsDirectory` | Directory searched for the JITWatch `DUMP_*` dump directories                                              | staged log's directory    |
| `includeJdkSources`  | Resolve the JDK's `src.zip` for source viewing (`true`/`false`)                                            | `true`                    |
| `jdkHome`            | JDK installation path for source resolution                                                                | running JVM's `java.home` |

Invalid `projectDirectory`/`classLocations`/`sourceLocations`/`artifactsDirectory` values fail
the upload with `422 INVALID_LOG`; a non-boolean `includeJdkSources` answers `400
INVALID_REQUEST`; an invalid optional `jdkHome` only records a session warning. See
`openapi.yaml` for the full contract.

## Building

Requirements:

- **JDK 17**
- **Maven**
- Docker is optional.

Standard Maven build:

```bash
mvn -q verify
```

Package the application:

```bash
mvn -q package
```

The project currently uses a local JITWatch binary:

```
lib/jitwatch-ui-1.7.0-shaded-win-x64.jar
```

This is a Windows-specific local `system`-scope dependency. The current build is therefore not yet a portable JITWatch
distribution.

See [DOCKER.md](DOCKER.md) for the existing build notes and Docker workflow.

## Project structure

The current source tree is organized around the following responsibilities:

```
src/main/java/com/observe/

├── domain/                 Core business logic, grouped by bounded context
│   ├── analysis/
│   │   ├── model/          Parsed report/domain models (AnalysisReport, ParserInfo)
│   │   ├── parser/         Log-format selection, parse listeners, configuration loading
│   │   └── report/         Report construction (ParserReportFactory, info/ParserInfoExtractor)
│   │
│   ├── session/            SessionController, SessionService
│   │   ├── dto/            HTTP session response DTOs
│   │   ├── file_store/     Session report filesystem storage (atomic writes, deletion)
│   │   ├── model/          Session domain model
│   │   ├── repository/     Session persistence (SQL, JDBC)
│   │   └── serialization/  Report serialization abstraction + Java object implementation
│   │
│   └── workspace/          WorkspaceController, WorkspaceService
│       ├── dto/            HTTP workspace response DTOs
│       ├── model/          Workspace domain model
│       ├── repository/     Workspace persistence (SQL, JDBC)
│       └── validation/     Workspace name/description validation rules
│
├── server/             ApplicationContext (wiring, locks), CorsOrigins,
│                       ServerArgs (positional CLI arguments)
│
├── shared/
│   ├── io/             ExclusiveFileLock (OS-level advisory locks)
│   ├── persistence/    Database-independent persistence exception hierarchy
│   │   │               (PersistenceException, PersistenceAccessException,
│   │   │               PersistenceConstraintViolationException,
│   │   │               PersistenceUnexpectedResultException) and the
│   │   │               PersistenceExceptionTranslator contract
│   │   ├── jdbc/       JdbcTemplate, ConnectionProvider, row/binder contracts
│   │   └── sqlite/     SQLite data source, Liquibase migration, transaction
│   │                   manager, SQLite-specific exception translation
│   ├── transaction/    TransactionManager interface
│   ├── web/            Error handling (ApiErrors, ApiErrorCode), request correlation
│   ├── RequestValidation.java   Shared request limits (session name, upload filename)
│   └── StartupReconciliation.java  Crash-recovery of DB/filesystem inconsistencies
│
├── system/             Health/readiness (HealthController, HealthService)
│
├── exception/          Domain exceptions (InvalidLogFile, SessionNotFound,
│                       SessionParse, StorageFailed, WorkspaceMissing,
│                       WorkspaceConflict, ReportFileNotFound, SerializeRead,
│                       UploadFile)
│
├── demo/               Sample classes for generating HotSpot JIT logs (not used by server)
│
└── ApiServer.java      Application composition root / HTTP server
```

Persistence resources:

```
src/main/resources/db/
src/main/resources/logback.xml
src/main/resources/application.properties
```

Tests are organized by application area:

```
src/test/java/com/observe/
├── api/                Full API integration tests (real server, temp DB/store)
├── analysis/           Parser info extraction and report construction
├── server/             ApplicationContext wiring
├── session/            Session service, repository, file store, model,
│                       serialization, startup reconciliation, JITWatch
│                       class locations
├── shared/             JDBC template, persistence exception translation,
│                       SQLite data source, transaction manager, API error
│                       handling, multipart validation
├── system/             Health service
└── workspace/          Workspace service, repository, validation
```

The project intentionally keeps HTTP DTOs separate from internal analysis, persistence, and domain models.

## Technology stack

| Technology                   | Role                            |
|------------------------------|---------------------------------|
| Java 17                      | Runtime and language level      |
| Maven                        | Build and dependency management |
| Javalin 7.2.4                | REST API / HTTP server          |
| Jetty                        | Embedded HTTP runtime           |
| SQLite JDBC 3.46.1.0         | Local metadata database         |
| Liquibase 5.0.4              | Database migrations             |
| Java serialization           | Report persistence              |
| JITWatch 1.7.0               | HotSpot LogCompilation parsing  |
| Jackson 2.22.4               | JSON serialization              |
| Commons Configuration 2.15.1 | Configuration file loading      |
| JUnit 5.13.4                 | Testing                         |
| AssertJ 3.27.7               | Test assertions                 |
| Mockito 5.24.0               | Test mocking                    |
| SLF4J 2.0.20 + Logback 1.6.4 | Logging                         |
| Lombok 1.18.48               | Boilerplate reduction           |

## JITWatch dependency

The current build uses:

```
lib/jitwatch-ui-1.7.0-shaded-win-x64.jar
```

as a local Maven `system` dependency.

This dependency is currently Windows-specific. The project therefore treats portability of the JITWatch runtime as a
future improvement rather than claiming cross-platform support today.

## Frontend boundary

A web frontend lives in [frontend/](frontend/README.md) (React + TypeScript) and talks to the API over REST/JSON.

The intended boundary is:

```
Frontend
   |
   | REST / JSON
   v
JIT Observatory API
   |
   +-- workspace/session metadata
   +-- persisted ParserInfo report
   +-- compiled-methods analysis
```

The frontend should depend only on the public HTTP contract defined by the API and [openapi.yaml](openapi.yaml).

It should **not** depend directly on:

- SQLite tables;
- filesystem paths;
- serialized report files or their binary layout;
- repository classes;
- internal analysis models.

The frontend is an interactive developer tool for exploring the report: session summaries, parser health and
diagnostics, and compiled-methods analysis.

## Testing

The repository contains unit and integration coverage for the current backend, including:

- API integration behavior;
- workspace persistence and validation;
- session persistence;
- session/workspace ownership;
- upload validation;
- startup reconciliation;
- health checks;
- report serialization.

Run the full suite with:

```bash
mvn -q verify
```

## Documentation

Additional project documentation:

- [DOCKER.md](DOCKER.md) — build and Docker notes
- [HSDIS-BUILD.md](HSDIS-BUILD.md) — building `hsdis-amd64.dll` so HotSpot logs contain real assembly
- [JITWATCH-JDK-COMPAT.md](JITWATCH-JDK-COMPAT.md) — required JVM flags, running against different JDKs, and what
  changes per JDK in JITWatch parsing
- [openapi.yaml](openapi.yaml) — authoritative HTTP API contract
- [JITWATCH-COVERAGE.md](JITWATCH-COVERAGE.md) — JITWatch capability/coverage notes

## Release status

Current version:

```
0.0.1-alpha
```

The current backend milestone is to stabilize the API and persistence contract before implementing the web frontend.

The immediate product direction is:

1. stabilize the current workspace/session/report API;
2. expose richer JIT report data through the report model;
3. build the interactive frontend around the stable API;
4. add richer method, compilation, and timeline observability as the report schema evolves.

## Design principles

1. **Observe, don't optimize.** The tool exposes JVM/JIT behavior rather than automatically changing it.
2. **Preserve evidence.** Parsed information should not be discarded unnecessarily.
3. **Separate metadata from report payloads.** SQLite handles relational metadata; report snapshots live in files.
4. **Keep report storage opaque.** Java serialization is an internal persistence detail; consumers should not depend on
   the binary layout, SQLite tables, or filesystem paths.
5. **Keep storage behind the API.** Consumers should not depend on SQLite or filesystem layout.
6. **Make failure semantics explicit.** Database/filesystem consistency and recovery behavior are deliberate.
7. **Build incrementally.** The current ParserInfo report is the foundation for richer JIT observability data.
