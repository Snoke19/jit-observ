# Building and running

## Build

```bash
mvn -q verify
mvn -q package
```

`mvn verify` compiles and runs the full test suite. `mvn package` produces a jar **without** a `Main-Class` manifest
entry, so `java -jar` will not start the
server. Use the classpath below instead.

## Run from the classpath

```bash
mvn -q compile dependency:copy-dependencies -DoutputDirectory=target/deps
java -cp "target/classes:target/deps/*:lib/*" com.observe.ApiServer
```

On Windows use `;` instead of `:`:

```powershell
java -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer
```

`lib/*` is required. JITWatch is declared with `system` scope, and
`dependency:copy-dependencies` does not copy system-scope jars into
`target/deps`, so leaving it out fails at runtime with `NoClassDefFoundError`.

The optional positional arguments are `[port] [host]`; the defaults are `8080`
and `127.0.0.1`. The server creates `data/jit-observ.db` and
`data/workspaces/` under the working directory.

Only one process may use a database/report-root pair at a time. The application
takes exclusive locks on `<database>.lock` and `<report-root>/.jit-observ.lock`
and fails startup if another instance owns either one.

## Analysis configuration

`src/main/resources/application.properties` is read on every upload. The path
settings ship blank: no project class locations are configured, so application
classes may not resolve and the upload records a warning. JDK sources are still
added when `includeJdkSources=true` and `src.zip` is found. The supported keys
are:

| Key                  | Meaning                                                                                  |
|----------------------|------------------------------------------------------------------------------------------|
| `projectDirectory`   | Base directory for relative paths; defaults to the staged log's directory                |
| `classLocations`     | Compiled classes/JARs JITWatch may load (comma-separated)                                |
| `sourceLocations`    | Source directories/JARs for source lookup (comma-separated)                              |
| `artifactsDirectory` | Base directory for lambda/class dump directories; defaults to the staged log's directory |
| `includeJdkSources`  | Add the JDK's `src.zip` when it can be found                                             |
| `jdkHome`            | JDK used to locate `src.zip`; defaults to `java.home`                                    |

Uploaded logs are staged under `java.io.tmpdir/jit-observ-uploads`, and the
parser derives its default project and artifacts directory from the directory
of the log it parses. For uploads that is the server's temporary upload
directory, not the directory the log was produced in, so relative class,
source and artifact paths do not resolve against the uploading machine.
Production deployments should set `projectDirectory` to an absolute existing
path, and set `artifactsDirectory` as well when using the
`DUMP_LAMBDA_PROXY_CLASS_FILES` / `DUMP_CLASS_FILES` lookup.

For local development, compile first and then set `projectDirectory` to the
repository root and `classLocations=target/classes`. A configured path that
does not exist makes every upload fail with `422 INVALID_LOG`.

When `<artifactsDirectory>/DUMP_LAMBDA_PROXY_CLASS_FILES` or
`/DUMP_CLASS_FILES` exists and is readable, it is added to the class locations
automatically.

## Docker

```bash
docker build -t jit-observ .
docker run -d -p 127.0.0.1:8080:8080 -v jit-observ-data:/app/data jit-observ
```

The image runs the full `mvn verify` suite while building, then serves the API
on port 8080 with data persisted in the `jit-observ-data` volume. The example
publishes the port on host loopback for local use. The server binds `0.0.0.0`
inside the container so Docker can route traffic; this does not restrict the
host-side published port.

The API has no authentication or authorization. Anyone who can reach it can
read or delete workspace data and upload logs; CORS does not protect against
direct HTTP clients. Local processes and clients with access to the container
network may still reach it. Do not expose it remotely or use it in a shared
environment until authentication and authorization are implemented.

Smoke-test an image by booting it and probing `/api/workspaces`:

```bash
docker run -d --rm --name jit-observ-test -p 127.0.0.1:8080:8080 jit-observ
curl -fsS http://localhost:8080/api/workspaces
docker rm -f jit-observ-test
```

## Releasing

Pick the version, make sure `pom.xml` and `openapi.yaml` carry it, tag, and
push:

```bash
git tag 0.0.1-alpha
git push origin 0.0.1-alpha
```

## JITWatch dependency

`lib/jitwatch-ui-1.7.0-shaded-win-x64.jar` is a local binary dependency,
declared with `system` scope. `system` scope is deprecated, but it is the only
way to point at a plain file in the repository. To avoid the warning, install
the jar into your local repository once and swap in a normal dependency:

```bash
mvn install:install-file \
    -Dfile=lib/jitwatch-ui-1.7.0-shaded-win-x64.jar \
    -DgroupId=com.chrisnewland -DartifactId=jitwatch -Dversion=1.7.0 -Dpackaging=jar
```

The jar is Windows-specific, so cross-platform builds are not supported yet.
The other runtime dependencies (Javalin/Jetty, SQLite, Liquibase, Jackson,
SLF4J/Logback, Lombok) are declared in `pom.xml`; there is no CLI framework.

## Diagnostics

`src/main/resources/logback.xml` writes timestamped log lines to stdout.
Container output is available through `docker logs`; when running from a
classpath, redirect stdout if the log volume is a problem.

During parsing, JITWatch's bytecode loader may log `ClassNotFoundException`
lines from `com.chrisnewland.jitwatch.util.ParseUtil`. Those are classes it
could not resolve, not a failure of the server. Configure `classLocations` (and
optionally `sourceLocations`) to improve resolution.
