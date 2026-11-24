# AGENTS.md

JIT Observatory: a Javalin REST API (Java 17 / Maven) that accepts HotSpot
`-XX:+LogCompilation` logs, parses them with JITWatch 1.7.0, and persists a
report (`report.json`, Jackson JSON) plus workspace/session
metadata in SQLite. Entry point: `com.observe.ApiServer`. It observes JIT
behavior; it does not optimize or benchmark anything.

## Commands

```bash
mvn -q verify                                        # compile + full test suite
mvn -q -Dtest=ApiIntegrationTest test                # one class
mvn -q -Dtest=ApiIntegrationTest#test_session_lifecycle test   # one method
mvn -q -DskipTests compile
```

- `mvn verify` is the only quality gate: no formatter, linter, coverage plugin,
  or CI workflow is configured. Don't add one unasked.
- `mvn package` produces a jar **without** `Main-Class`; `java -jar` will not
  start it. Run from a classpath instead:
  `mvn -q compile dependency:copy-dependencies -DoutputDirectory=target/deps`
  then `java -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer [port] [host]`. (Dockerfile shows the same
  layout;
  `:` instead of `;` on non-Windows.)
- The repo has no `mvnw` and `mvn` may not be on PATH. If Maven reports
  `JAVA_HOME ... not defined correctly`, set `JAVA_HOME` to a JDK 17 (e.g. `C:\Users\Alex\.jdks\corretto-17.0.21`) and
  use IntelliJ's bundled
  Maven or a distribution under `~/.m2/wrapper/dists`.
- Full-suite output is enormous (`com.observe` is DEBUG in `logback.xml`,
  Liquibase logs at INFO). Filter or redirect; the summary is at the end.

## Environment and config gotchas

- Parser configuration is **per upload**, sent as three **required** multipart
  form fields on `POST /workspaces/{workspaceId}/sessions` (there is no global
  properties file; `application.properties` was removed).
  `ParseConfiguration.from(ctx)` in `SessionController` builds the domain
  `ParseConfiguration`, which `SessionService` passes through to
  `SessionAnalysis`/`SessionParserConfigurer`. A missing or blank field fails
  the request as `400 INVALID_REQUEST`; there are no other configuration
  fields, and unknown form fields are ignored:
  - `logFormat` — required, keys matched case-insensitively (hotspot, j9,
    graal); there is no default. An unknown key fails the request as
    `400 INVALID_REQUEST` with the known keys listed; a known key without a
    registered parser (j9, graal) fails the parse as `422 INVALID_LOG` (this
    build registers the HotSpot parser only).
  - `projectDirectory` — required, existing readable base directory; relative
    values resolve against the server's working directory. A value that is
    not a readable directory (or is an invalid path) fails the parse as
    `422 INVALID_LOG`. Class locations are derived from it:
    `<projectDirectory>/target/classes`, plus
    `<projectDirectory>/DUMP_LAMBDA_PROXY_CLASS_FILES` and
    `<projectDirectory>/DUMP_CLASS_FILES` when they exist as readable
    directories. Source locations: `<projectDirectory>/src/main/java`.
  - `jdkHome` — required; relative values resolve against the project
    directory. The first readable `lib/src.zip`, `src.zip`, `jre/src.zip` or
    `jre/lib/src.zip` under it (also the parent's `src.zip` locations when
    the directory is named `jre`) is added to the source locations. A
    missing, unreadable or malformed jdkHome never fails the parse: it
    records a configuration warning and JDK sources are simply unavailable.
    Configuration problems never fail the parse: they are recorded per session
    on `ParserInfo.configurationWarnings` (kept separate from the JITWatch
    diagnostics) and drive the session's WARN status. Current warnings: no
    class locations found under the project directory, or a jdkHome without a
    readable src.zip.
- JITWatch 1.7 keeps parser state in static fields, so
  `SessionAnalysis.parse` is `synchronized`: parsing is serialized
  process-wide. Do not parallelize upload parsing.
- Only one process may use a database/report-root pair. `ApplicationContext`
  takes exclusive OS locks on `<database>.lock` and `<report-root>/.jit-observ.lock`
  and fails startup otherwise. Never point the app at `data/` while another
  instance is running. Tests avoid this with `@TempDir`.
- The JITWatch dependency is a Windows-only, `system`-scope jar (`lib/jitwatch-ui-1.7.0-shaded-win-x64.jar`).
  Cross-platform builds are a
  known open issue, not a bug to fix inline.
- Upload parsing is synchronous: create-and-upload inserts the session row as
  `RUNNING` in one transaction (creation is the claim) -> staged temp file in
  `java.io.tmpdir/jit-observ-uploads` -> parse -> serialize `report.json` ->
  atomic move -> update row. Each request creates its own session, so there is
  no claim race; `RUNNING` orphans become `FAILED` during startup reconciliation.

## API and persistence conventions

- `openapi.yaml` is the authoritative HTTP contract; keep it in sync with any
  behavior change. DTOs (`*/dto`) are separate from domain models — never
  expose repositories, filesystem paths, or the serialized layout.
- Error bodies are always exactly `{code, message}`; `code` is a frozen
  `ApiErrorCode`. All of them are built by the exception handlers in
  `shared/web/ApiErrors` (registered for exceptions from
  `com.observe.exception` and `IllegalArgumentException`); controllers never
  construct `{code, message}` bodies themselves (the health 503 carries a
  `HealthResponse`, not an error body).
- `ApiIntegrationTest` asserts the parser-info JSON field-by-field — the
  complete set of `ParserInfo` properties (currently 25) — so the served JSON
  cannot silently drift from the contract. Adding report data means updating
  that assertion and `openapi.yaml`, not just `ParserInfo`.
- Reports are Jackson JSON documents (`JsonReportSerializer`), intentionally
  unmigrated: unknown properties are ignored on read, so reports written by an
  earlier application version still load, but a section a version never wrote
  stays null and its endpoints answer `404 REPORT_READ_FAILED`. The stored
  report file is capped at 64 MiB; a larger file is treated as unreadable (`422 REPORT_READ_FAILED`). The only supported
  recovery for an unreadable
  report is delete the session and re-upload.
- Schema changes: add a new changeset file under
  `src/main/resources/db/changelog/changes/` and include it in
  `db.changelog-master.xml`. Existing changesets are applied history; don't
  edit them.

## Code layout (only the non-obvious parts)

- `ApiServer` = Javalin setup only (JSON, limits, CORS, routes).
  `server/ApplicationContext` = locks, Liquibase migration, startup
  reconciliation, object wiring. `server/ServerArgs` = positional args.
- `session/file_store/SessionFileStore` owns all report filesystem paths;
  `session/serialization` holds the report serializer.
- `com.observe.exception` = domain failures; `shared/web` = HTTP mapping;
  `system` = health; `com.observe.demo` = sample classes for generating logs,
  not used by the server.
- Tests: `ApiIntegrationTest` boots a real server on an ephemeral port with a
  temp DB/store and drives it over HTTP, including a real `target/classes`
  project layout. `SessionParserConfigurerTest` pins the class/source
  location-derivation rules — don't replace them with mocks.

## Documentation

- Trust `pom.xml`, `ApiServer`/`ApplicationContext`, and tests over prose.
- The repository has no Maven wrapper, and the build never produces
  `target/cp.txt`; derive run commands from the current `pom.xml`/`AGENTS.md`.
