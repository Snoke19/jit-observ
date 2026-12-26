# JIT Observatory

<p align="center">
  <strong>Make JVM compilation behavior visible.</strong>
  <br />
  Explore, understand, and investigate how Java HotSpot JIT compiler works at runtime.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black" alt="React 19" />
  <img src="https://img.shields.io/badge/TypeScript-5-3178C6?logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/JITWatch-1.7.0-blue" alt="JITWatch 1.7.0" />
  <img src="https://img.shields.io/badge/Status-Active%20Development-yellow" alt="Active Development" />
</p>

---

![JIT Observatory Preview](docs/img.png)

## What is JIT Observatory?

The JVM does much more than execute Java bytecode.

Behind every running Java application, HotSpot continuously profiles execution, identifies frequently executed methods,
compiles code at different optimization levels, performs inlining, and reacts to changing runtime conditions.

Much of this activity is available through HotSpot compilation logs. However, understanding what actually happened often
means digging through thousands of lines of raw XML.

**JIT Observatory makes that information accessible.**

It transforms HotSpot compilation logs into structured analysis reports and provides a web-based workbench where
developers can explore JIT compiler activity, investigate compiled methods, and understand how compilation evolves
during application execution.

Instead of treating JIT compilation as a black box, JIT Observatory gives developers a way to inspect the evidence
behind JVM optimization decisions.

## Why does it matter?

Java performance is closely connected to how the JVM compiles and optimizes application code.

Questions that are difficult to answer from application code alone include:

- Which methods were actually compiled by HotSpot?
- Which compiler tier compiled a particular method?
- How often was a method compiled?
- Did a method undergo multiple compilation attempts?
- When did compilation start and when was native code emitted?
- Which methods were compiled using On-Stack Replacement (OSR)?
- How did compilation activity evolve during execution?

JIT Observatory is designed to help investigate these questions using actual JVM compilation data.

**It is an observability tool, not an automatic optimizer.**

It does not rewrite source code, modify JVM decisions, or tell developers which optimizations they must apply. Instead,
it provides structured runtime information so developers can make informed decisions themselves.

---

## Explore JVM compilation behavior

The project currently focuses on making HotSpot compilation data easier to inspect and understand.

| Area                     | What it provides                                                                               |
|--------------------------|------------------------------------------------------------------------------------------------|
| **Compiled Methods**     | Explore methods compiled by HotSpot and inspect their compilation metadata.                    |
| **Compilation Levels**   | Investigate compiler levels and compiler distribution.                                         |
| **OSR Compilation**      | Identify on-stack replacement compilation where the log provides the relevant information.     |
| **Compilation Metadata** | Inspect compile IDs, compilation kinds, native code sizes, and available timing information.   |
| **Parser Diagnostics**   | Inspect JVM metadata, resolved classes, classpath information, and parsing warnings or errors. |
| **Analysis Sessions**    | Organize multiple log analyses into workspaces and sessions.                                   |

The internal report model also retains individual compilation entries for each method. The current REST API and frontend
expose method-level summaries and selected compilation metadata. A complete compilation-history interface is a potential
next step.

## How it works

JIT Observatory uses JITWatch to parse HotSpot compilation logs and extracts structured information for its own analysis
model.

<p align="center">
  <strong>Java Application</strong>
  <br />
  <code>-XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation</code>
  <br />
  ↓
  <br />
  <strong>HotSpot Compilation Log</strong>
  <br />
  <code>hotspot.log</code>
  <br />
  ↓
  <br />
  <strong>JITWatch Parser</strong>
  <br />
  ↓
  <br />
  <strong>Analysis and Report Generation</strong>
  <br />
  ↓
  <br />
  <strong>JSON Report + SQLite Metadata</strong>
  <br />
  ↓
  <br />
  <strong>REST API</strong>
  <br />
  ↓
  <br />
  <strong>JIT Observatory Web Workbench</strong>
</p>

The resulting report can be persisted and explored independently of the original parsing operation.

## Application preview

Screenshots of the actual application will be added here as the interface evolves.

<!--
<p align="center">
  <img src="docs/images/workbench.png" alt="JIT Observatory Workbench" width="100%" />
</p>
-->

Recommended screenshots:

- Workspace and session overview
- Compiled methods table
- Method analysis and compilation metadata
- Parser diagnostics

---

## Architecture

JIT Observatory consists of two applications working together.

### Backend

A Java-based REST API responsible for:

- Accepting and managing compilation log uploads.
- Running JITWatch parsing.
- Extracting structured analysis data.
- Persisting reports and session metadata.
- Providing analysis data through REST endpoints.
- Managing workspace and session lifecycle.

### Frontend

A React-based web application responsible for:

- Managing workspaces and analysis sessions.
- Displaying parser information and diagnostics.
- Exploring compiled methods.
- Filtering and navigating analysis results.
- Presenting JVM compilation data in an interactive workbench.

### Analysis model

The current persisted analysis report has two primary sections:

```text
AnalysisReport
├── ParserInfo
│   ├── JVM metadata
│   ├── Resolved classes
│   ├── Class locations
│   └── Parser diagnostics
│
└── CompiledMethodsInfo
    ├── Compiled methods
    ├── Compilation entries
    ├── Compiler distribution
    ├── Compilation kind distribution
    ├── Compilation level distribution
    └── Native code size statistics
```

Workspace and session metadata are stored separately in SQLite. Analysis reports are serialized as JSON.

---

## Technology stack

| Component           | Technology               |
|---------------------|--------------------------|
| Language            | Java 17                  |
| Backend framework   | Javalin 7.2.4            |
| HTTP server         | Embedded Jetty           |
| JIT log parser      | JITWatch 1.7.0           |
| Database            | SQLite                   |
| Database migrations | Liquibase                |
| JSON serialization  | Jackson                  |
| Logging             | SLF4J / Logback          |
| Frontend            | React 19                 |
| Frontend language   | TypeScript               |
| Build tool          | Vite                     |
| Routing             | React Router (Data Mode) |
| UI components       | shadcn/ui                |
| Styling             | Tailwind CSS 4           |
| Frontend testing    | Vitest                   |
| Backend testing     | JUnit 5                  |
| API specification   | OpenAPI 3.0.3            |

---

## REST API

The backend exposes a REST API under the `/api` prefix.

The complete API contract is maintained in [`openapi.yaml`](openapi.yaml).

### Main API resources

| Resource                                 | Responsibility                                            |
|------------------------------------------|-----------------------------------------------------------|
| `/api/workspaces`                        | Create, list, retrieve, and manage workspaces.            |
| `/api/workspaces/{workspaceId}/sessions` | Create and manage analysis sessions.                      |
| Session report endpoints                 | Retrieve parser information and compiled-method analysis. |

For exact endpoint definitions, request parameters, response schemas, and error codes, refer to the OpenAPI
specification.

### Session lifecycle

```text
PENDING → RUNNING → DONE
                   ↘ FAILED
```

A completed session can have one of the following statuses:

- `OK` — no reported parsing warnings or errors.
- `WARN` — parsing completed with warnings.
- `ERROR` — parsing completed with errors or incomplete information.

A session can be in the `DONE` state while still having an `ERROR` status. In that case, its report may remain
available.

---

## Getting started

### Prerequisites

- JDK 17
- Maven
- Node.js and npm (for the frontend)

### 1. Clone the repository

```bash
git clone https://github.com/Snoke19/jit-observ.git
cd jit-observ
```

### 2. Start the backend

Compile and verify the backend:

```bash
mvn -q verify
```

Copy runtime dependencies:

```bash
mvn -q compile dependency:copy-dependencies -DoutputDirectory=target/deps
```

Start the API server:

```bash
java --add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer
```

The server starts at:

```text
http://localhost:8080
```

Optional positional arguments:

```bash
java --add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer [port] [host]
```

Defaults:

- Port: `8080`
- Host: `127.0.0.1`

**Important:** The `lib/*` classpath entry is required because JITWatch is currently declared as a local Maven `system`
-scope dependency.

The `--add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED` flag lets JITWatch disassemble classes in-process on a
full JDK; without it on a JDK, the server spawns an external `javap` process per class and parsing is slow (a JRE has
neither `jdk.jdeps` nor `javap`, so bytecode lookup fails there). On Linux use `:` instead of `;` in the classpath.

### 3. Start the frontend

```bash
cd frontend
npm install
npm run dev
```

The frontend is available at:

```text
http://localhost:5173
```

To configure the backend URL, create `frontend/.env.local`:

```env
VITE_API_BASE_URL=http://localhost:8080
```

List available workspaces:

```bash
curl -fsS http://localhost:8080/api/workspaces
```

---

## Configuration

Parser configuration is supplied for each uploaded log through multipart form fields.

The session creation endpoint requires:

| Field              | Description                                                                     |
|--------------------|---------------------------------------------------------------------------------|
| `logFormat`        | Log format key. The current build registers the HotSpot parser.                 |
| `projectDirectory` | Existing, readable project base directory used for class and source resolution. |

Supported format keys include `hotspot`, `j9`, and `graal`, but only the HotSpot parser is currently registered in this
build.

Class and source locations are derived from the uploaded log: `java.class.path` entries are resolved against
`projectDirectory`, and `java.home` locates a readable JDK `src.zip`. Missing or unreadable entries produce a
configuration warning rather than failing parsing.

---

## Development

### Backend

Run the full verification suite:

```bash
mvn -q verify
```

Run a specific test class:

```bash
mvn -q -Dtest=ApiIntegrationTest test
```

Compile without running tests:

```bash
mvn -q -DskipTests compile
```

### Frontend

Run from the `frontend/` directory:

```bash
npm run lint
npm run build
npm test
```

Recommended verification order:

```text
lint → build → test
```

---

## Current limitations

JIT Observatory is under active development. The following limitations are important when running the current version.

### JITWatch dependency

The current integration uses a local JITWatch 1.7.0 shaded JAR:

```text
lib/jitwatch-ui-1.7.0-shaded-win-x64.jar
```

It is declared as a Maven `system`-scope dependency and is Windows-specific. Cross-platform compatibility is not
currently guaranteed.

### Parsing concurrency

JITWatch maintains parser state in static fields. To avoid concurrent access to shared parser state, log parsing is
serialized process-wide.

### Single application instance

The application acquires operating-system locks for its database and report storage.

Multiple application instances must not use the same data directory.

### Authentication

Authentication and authorization are not currently implemented.

Anyone who can access the API can interact with workspace data and upload logs. Do not expose the application to
untrusted networks.

### Report compatibility

Persisted reports are not currently migrated between application versions. Reports larger than 64 MiB are treated as
unreadable.

For additional operational details, refer to the API specification and application configuration.

---

## Roadmap

The long-term goal is to make JIT Observatory a comprehensive workspace for understanding HotSpot JIT behavior.

Potential development directions include:

| Area                         | Goal                                                                                            |
|------------------------------|-------------------------------------------------------------------------------------------------|
| **Compilation History**      | Explore individual compilation attempts and method evolution across tiers.                      |
| **Compilation Timeline**     | Visualize compilation activity over application execution time.                                 |
| **Inlining Analysis**        | Investigate successful and failed inlining decisions.                                           |
| **Deoptimization Analysis**  | Explore invalidations, uncommon traps, and related events.                                      |
| **Code Cache Analysis**      | Understand code cache usage, sweeper activity, and capacity events.                             |
| **Compiler Thread Activity** | Inspect compilation work and timing across compiler threads.                                    |
| **Bytecode and Assembly**    | Connect compilation decisions with generated machine code where the required data is available. |

These are planned development directions, not features currently available in the application.

---

## Project philosophy

JIT Observatory is built around one idea:

**You cannot understand JVM performance by looking only at your source code.**

The runtime makes decisions based on execution profiles, compilation history, runtime assumptions, and changing
application behavior.

The purpose of this project is to make those decisions more observable — giving Java developers better insight into what
actually happens inside the JVM.

---

<p align="center">
  <strong>JIT Observatory</strong>
  <br />
  <em>Make JVM compilation behavior visible.</em>
</p>