# Building and running

services:
parser:
environment:
JITWATCH_ARTIFACTS_DIR: /data/run
JITWATCH_CLASS_LOCATIONS: "/data/run/target/classes:/data/run/lib/app.jar"
volumes:

- ./artifacts:/data/run:ro

## The normal way

```bash
mvn -q package
mvn -q dependency:build-classpath -Dmdep.outputFile=target/cp.txt
java -cp "target/classes:$(cat target/cp.txt)" com.observe.Main --log hotspot.log
```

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
git tag 0.0.2-alpha
git push origin 0.0.2-alpha
```

The classpath is not just the JITWatch jar: the CLI is picocli, and diagnostics go
through slf4j to logback. `dependency:build-classpath` writes the `:`-separated (Linux)
or `;`-separated (Windows) list that `java -cp` expects, so the classpath cannot drift
out of step with the pom.

`lib/jitwatch-ui-1.7.0-shaded-win-x64.jar` is a local binary dependency, declared
with `system` scope. `system` scope is deprecated, but it is the only way to point at
a plain file in the repository. To avoid the warning, install the jar into your local
repository once and swap in a normal dependency:

```bash
mvn install:install-file \
    -Dfile=lib/jitwatch-ui-1.7.0-shaded-win-x64.jar \
    -DgroupId=com.chrisnewland -DartifactId=jitwatch -Dversion=1.7.0 -Dpackaging=jar
```

The upstream project also publishes `com.chrisnewland:jitwatch:1.7` to Maven Central,
but that artifact is not shaded: it pulls in `jitwatch-core` and JavaFX separately and
resolves `hsdis` for your platform rather than bundling the Windows build in this jar.

## Without Maven

You would have to supply picocli, slf4j and logback yourself, and Lombok is not
optional either - it is an annotation processor, so `javac` needs it on the processor
path. Maven is the supported route; treat this only as a debugging aid:

```bash
javac -cp "<picocli>:<slf4j>:<logback>:lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" \
       -processorpath lombok.jar \
       -d target/classes $(find src/main/java/com/observe -name "*.java")
```

## Diagnostics

`src/main/resources/logback.xml` sends log output to stderr, undecorated, so stdout
carries the report and nothing else. Without it, logback's default would write
timestamped, levelled lines to stdout and interleave them with the report. To discard
them: `java -cp ... com.observe.Main 2>/dev/null`.

## Put the application classes on the classpath

JITWatch can only report on a class if it can load that class's bytecode. Without
this, application classes are missing from the model and the member list looks
incomplete. Section 1.3 of the report prints the classpath JITWatch actually sees.

```bash
java -cp "target/classes:your-app.jar:$(cat target/cp.txt)" \
     com.observe.Main --log hotspot.log --filter com.yourpackage
```

## Assembly

Machine code is only produced when the `hsdis` disassembler library is present.
Section 1.4 reports whether it was found. Without it the report is still complete
apart from disassembly.

## Known limits of the source data

Some `JITStats` counters (`compiledByC1`, `compiledByC2`, `totalCompiledMethods`)
can read `0` even though the log clearly contains those compilations. JITWatch
only increments them for members it could resolve; classes that fail to load
leave the counters at zero. Section 6 and the tag census in section 7 are derived
from the log itself and are unaffected.

On stderr you will see many `ClassNotFoundException` lines from
`com.chrisnewland.jitwatch.util.ParseUtil`. That is JITWatch's bytecode loader
reporting classes it cannot find, not a failure of this tool.
