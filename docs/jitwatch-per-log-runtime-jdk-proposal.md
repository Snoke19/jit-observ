# Potential Update: Per-Log JITWatch Runtime JDK (Worker Process)

**Status:** Proposed / deferred  
**Scope:** Backend parsing architecture  
**Related code:** `ClassLocationConfigurer`, `JvmLogPropertiesReader`, `JvmClassPathEntries`, `JitLogAnalyzer`

## Background

JITWatch resolves classes referenced by a HotSpot compilation log through the runtime of the JVM in which it is
running. `ClassUtil.loadClassWithoutInitialising` calls `Class.forName(name, false, disposableClassLoader)`, where
`DisposableURLClassLoader` is a `URLClassLoader` whose parent is the system class loader. Parent-first delegation
means JDK classes come from the running JVM, while configured and parsed class locations are only searched for classes
not found in that runtime.

As a result, analyzing a log produced by JDK 17 on a JITWatch process running on JDK 27 (or vice versa) can produce:

- `ClassNotFoundException` or `NoClassDefFoundError` warnings when JDK-internal classes differ or disappear;
- `UnsupportedClassVersionError` and a failed parse when application class files are newer than the JITWatch runtime;
- missing or incomplete model classes even when the log itself parses.

The safe current rule is therefore: run the JIT Observatory server on the same major JDK version that produced the
logs being analyzed. Patch versions do not need to match.

## Proposed update

Keep the server on the newest JDK, but execute each parse in a short-lived child JVM using the JDK that matches the
log:

1. On upload, read the log's `<vm_version>` / `<release>` block to determine the required major version and read
   `java.home` from `<properties>`.
2. Select the JDK executable for that major version:
    - preferred: an explicit server configuration mapping such as `17 -> /opt/jdks/17`, `27 -> /opt/jdks/27`;
    - optional: the log's `java.home`, but only when it resolves to an installed, allowlisted directory on the server
      containing `bin/java` (`bin/java.exe` on Windows).
3. Start a worker JVM with `ProcessBuilder`, passing the staged log, `projectDirectory`, log format, and a temporary
   report output path.
4. The worker runs `JitLogAnalyzer.parse(...)` on the selected JDK and writes the serialized report.
5. The server validates the result and size limit, moves the report into `SessionFileStore`, and updates the session
   as usual.

The worker classpath must contain the application, dependencies, and the JITWatch jar. Worker bytecode must be
compatible with the oldest JDK it is expected to run on: the JITWatch 1.7 jar targets Java 8, while the current
application targets Java 17, so supporting logs from JDK 8–16 would require a smaller worker compiled for an older
target or a documented minimum supported JDK.

## Advantages

- **Independent server runtime:** the main server can run on the latest JDK without forcing every analyzed log to
  come from that JDK.
- **Correct per-log class resolution:** each parse uses the JDK major version from the log, avoiding most internal
  class mismatches and `UnsupportedClassVersionError` failures.
- **Mixed-version support on one endpoint:** a single server can accept logs from JDK 17, 21, 27, etc., provided the
  matching JDKs are installed and configured.
- **Better isolation:** JITWatch's static parser state is isolated per worker process; a crash, `System.exit`, or OOM
  in one parse cannot corrupt the server or another parse.
- **Potential parallelism:** separate worker processes make it possible to parse different sessions concurrently,
  whereas in-process parsing is currently serialized because of JITWatch's static state.
- **Clean failure boundary:** missing JDK, worker crash, or unsupported class-file version can be reported per
  session without affecting the server process.

## Disadvantages

- **More architecture and code:** requires a worker entry point, process lifecycle management, IPC/file transfer,
  timeout handling, cleanup, resource limits, logging, and new integration tests.
- **JDKs must still be installed:** the worker does not remove the dependency on matching JDKs; it only moves which
  process uses them. Containers would need multiple JDK installations or separate images/volumes.
- **Untrusted `java.home` is a security risk:** the log is user-supplied input, and blindly executing a path read from
  it can become arbitrary executable launch. A strict allowlist or configuration map is mandatory; path validation
  alone is not sufficient.
- **Paths are machine-specific:** `java.home` is the path on the machine that produced the log and often does not
  exist on the server, especially across Windows/Linux or container boundaries. JITWatch may also need a matching
  `src.zip` for sources, which a JRE image may not provide.
- **Worker compatibility constraints:** the current application is compiled for Java 17. Parsing older logs (JDK
  8–11) would require a separately compiled worker or dropping support for those versions.
- **Startup and I/O overhead:** spawning a JVM per upload adds latency; transferring a potentially large report from
  worker to server adds extra disk I/O. A worker pool would add more complexity if throughput matters.
- **More failure modes:** orphaned processes, partial report files, stdout/stderr flooding, zombie cleanup, missing
  executable permissions, and per-process memory limits must all be handled.
- **Static-state isolation has a cost:** each worker pays JITWatch startup and possibly classpath scanning costs,
  unlike a long-lived in-process parser.
- **No automatic source resolution:** a worker JDK still needs `src.zip` or project sources to display source code;
  `java.home` alone does not guarantee it.

## Alternatives and recommendation

### 1. Run the server on the log's JDK major version (recommended default)

Operate one server/container per JDK major version, for example JDK 17 and JDK 27, each with its own port and data
directory. The application already takes exclusive locks on the database and report root, so separate instances need
separate data directories. This is the smallest solution and matches the current deployment (`eclipse-temurin:17-jre`).

### 2. Add a mismatch warning only

`ParserInfo.jdkMajorVersion` already records the log's major version. A configuration warning could compare it with
`Runtime.version().feature()` and mark mismatched sessions as `WARN` without changing where parsing runs. This is a
small, low-risk improvement; existing test fixtures that use synthetic newer log headers on JDK 17 may need updates.

### 3. Per-log worker process (only when needed)

Implement the worker design only if the product requires a single server endpoint to accept logs from multiple JDK
major versions dynamically. Prefer an explicit `major -> JDK home` configuration map over executing arbitrary
`java.home` values from uploaded logs.

**Current decision:** defer the worker update. Keep the server pinned to the same major JDK as the analyzed logs unless
mixed-version parsing on a single instance becomes a concrete requirement.
