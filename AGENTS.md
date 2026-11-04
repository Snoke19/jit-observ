# AGENTS.md

JIT Observatory: a Javalin REST API (Java 17 / Maven) that accepts HotSpot
`-XX:+LogCompilation` logs, parses them with JITWatch 1.7.0, and persists a
report (`report.ser`, Java object serialization) plus workspace/session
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
  then `java -cp "target/classes;target/deps/*" com.observe.ApiServer [port] [host]`. (Dockerfile shows the same layout;
  `:` instead of `;` on non-Windows.)
- The repo has no `mvnw` and `mvn` may not be on PATH. If Maven reports
  `JAVA_HOME ... not defined correctly`, set `JAVA_HOME` to a JDK 17 (e.g. `C:\Users\Alex\.jdks\corretto-17.0.21`) and
  use IntelliJ's bundled
  Maven or a distribution under `~/.m2/wrapper/dists`.
- Full-suite output is enormous (`com.observe` is DEBUG in `logback.xml`,
  Liquibase logs at INFO). Filter or redirect; the summary is at the end.

## Environment and config gotchas

- `src/main/resources/application.properties` is **runtime** config, read on
  every upload by `SessionAnalysis.loadDefaults()`. It holds absolute
  machine-specific paths (`projectDirectory`, `jdkHome`) and
  `classLocations=target/classes`. If those paths don't exist, every upload
  fails as `422 INVALID_LOG`. Run `mvn compile` before uploading so
  `target/classes` exists. Don't delete the file to "fix" it — uploads then
  silently lose class resolution.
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
- Upload parsing is synchronous: conditional SQL claim (`PENDING`/`FAILED` ->
  `RUNNING`) -> staged temp file in `java.io.tmpdir/jit-observ-uploads` ->
  parse -> serialize `report.ser` -> atomic move -> update row. Concurrent
  uploads of one session get `409`; `RUNNING` orphans become `FAILED` during
  startup reconciliation.

## API and persistence conventions

- `openapi.yaml` is the authoritative HTTP contract; keep it in sync with any
  behavior change. DTOs (`*/dto`) are separate from domain models — never
  expose repositories, filesystem paths, or the serialized layout.
- Error bodies are always exactly `{code, message}`; `code` is a frozen
  `ApiErrorCode`. Handlers live in `shared/web/ApiErrors` (registered for
  exceptions from `com.observe.exception`), but a few responses are built
  directly in controllers (e.g. `REPORT_READ_FAILED` in `SessionController`).
- `ApiIntegrationTest` asserts the parser-info JSON field-by-field (`parser.size() == 17`). Adding report data means
  updating that test and
  `openapi.yaml`, not just `ParserInfo`.
- Reports are Java-serialized and intentionally unmigrated. The only supported
  recovery for an unreadable report is delete the session and re-upload.
- Schema changes: add a new changeset file under
  `src/main/resources/db/changelog/changes/` and include it in
  `db.changelog-master.xml`. Existing changesets are applied history; don't
  edit them.

## Code layout (only the non-obvious parts)

- `ApiServer` = Javalin setup only (JSON, limits, CORS, routes).
  `server/ApplicationContext` = locks, Liquibase migration, startup
  reconciliation, object wiring. `server/ServerArgs` = positional args.
- `workspace/file_store/WorkspaceFileStore` owns all report filesystem paths;
  `workspace/file_store/serialization` holds the report serializer. (README still lists `session/serialization` —
  stale.)
- `com.observe.exception` = domain failures; `shared/web` = HTTP mapping;
  `system` = health; `com.observe.demo` = sample classes for generating logs,
  not used by the server.
- Tests: `ApiIntegrationTest` boots a real server on an ephemeral port with a
  temp DB/store and drives it over HTTP. `JitWatchClassLocationsIntegrationTest`
  compiles a probe class at test time and asserts real JITWatch model
  differences — don't replace it with mocks.

## Stale docs — don't trust blindly

- `DOCKER.md` describes a removed CLI (`com.observe.Main`, picocli, report
  sections). The current app is the REST API only.
- README's run command uses `target/cp.txt`, which the build never generates.
- Trust `pom.xml`, `ApiServer`/`ApplicationContext`, and tests over prose.
