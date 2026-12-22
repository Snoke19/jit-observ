# JITWatch Coverage

**JIT Observatory version:** 0.0.1-alpha  
**JITWatch:** 1.7.0  
**Current scope:** parser metadata and report persistence

This document describes what JIT Observatory currently consumes from JITWatch, what is persisted in the current report,
and what is intentionally still outside the report model.

It replaces the previous audit that described the removed Main CLI and a lossless tag-by-tag report. The current
application no longer exposes that CLI and does not currently persist every JITWatch model object.

## 1. Current integration

JIT Observatory uses the JITWatch parser/model to process HotSpot:

~~~text
java -XX:+LogCompilation ...
~~~

The current upload flow is:

~~~text
HotSpot LogCompilation file
          |
          v
      JITWatch 1.7.0
          |
          v
      ILogParser
          |
          +---- parser metadata
          +---- read-only JIT data model
          +---- SplitLog
          +---- parsed classpath
          |
          v
    ParserInfoExtractor
          |
          v
       ParserInfo
          |
          v
    AnalysisReport
          |
          v
       report.json
~~~

The application uses JITWatch as the parsing/model layer. It does not currently expose the complete JITWatch model
through the REST API.

## 2. Data currently extracted from JITWatch

The current ParserInfoExtractor populates ParserInfo.

### Parser-level information

| JITWatch source                           | Current use                                                                                                                                    |
|-------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| ILogParser.getVMCommand()                 | Persisted as mainClass (the `<vm_arguments><command>` element, i.e. the main class / launcher target — never the JVM arguments)                |
| ILogParser.hasParseError()                | Persisted as hasParseError                                                                                                                     |
| ILogParser.isHiddenClassWarningNeeded()   | Persisted as hiddenClassWarningNeeded                                                                                                          |
| ILogParser.getHiddenClassWarningMessage() | Persisted when available                                                                                                                       |
| ILogParser.getParsedClasspath()           | Class locations are persisted                                                                                                                  |
| ILogParser.getSplitLog()                  | Split-log counts are persisted; the raw header lines are not (they carry the producer's JVM arguments, system properties and filesystem paths) |
| ILogParseErrorListener output             | Persisted as parseErrors                                                                                                                       |
| JITWatch log-listener messages            | Persisted as logMessages                                                                                                                       |

Optional JITWatch APIs are guarded so that a missing optional method does not prevent the report from being created.

### JIT data model

| JITWatch source                            | Current use                                                                     |
|--------------------------------------------|---------------------------------------------------------------------------------|
| IReadOnlyJITDataModel.getJDKMajorVersion() | Persisted as jdkMajorVersion                                                    |
| IReadOnlyJITDataModel.getBaseTimestamp()   | Persisted as baseTimestamp (epoch milliseconds, the `time_ms` attribute value)  |
| IReadOnlyJITDataModel.getEndOfLogTag()     | Persisted as parseCompleted (true when the model contains `<hotspot_log_done>`) |
| PackageManager root package tree           | Fully-qualified registered classes (modelClasses) are collected recursively     |

Registered classes are sorted before being persisted. Registration does not imply bytecode availability.

### Split-log information

When available, the current report records:

- header line count (the raw header lines themselves are never persisted);
- class-loader line count;
- compilation line count;
- assembly line count.

Two safe facts are extracted application-side from the raw header lines and nothing else is kept:

- `<vm_version><release>` text, persisted as vmVersion;
- `java.class.path=` entries, used as the classLocations fallback when JITWatch parsed no class locations from
  `[Loaded ...]` lines.

## 3. Disassembler / hsdis information

The report does not currently record whether the `hsdis` disassembler was available. `assemblyLines` is only the count
of assembly lines JITWatch found in the log; it does not prove that decoded instructions are present.

JITWatch's `DisassemblyUtil.isDisassemblerAvailable()` cannot be used for this: it checks the filesystem of the machine
that *parses* the log, which says nothing about the machine that produced it. `assemblyLines > 0` is the only
log-derived
signal.

## 4. Current persisted report

The current report model is:

~~~text
AnalysisReport
└── ParserInfo
~~~

The report is persisted as `report.json`, written with `ObjectOutputStream` and read with `ObjectInputStream`; there is
no intermediate schema.

### Log identity

- logFile
- mainClass (the log header's `<vm_arguments><command>` element; JVM arguments are never persisted or exposed)

### JVM / timing

- jdkMajorVersion
- baseTimestamp
- vmVersion (extracted application-side from the header's `<vm_version><release>` block)

### Parser environment

- parserName
- parserVersion
- jitLogFormat

### Classes / classpath

- modelClasses (classes registered in JITWatch's model during parsing; not an indication of bytecode availability)
- classLocations (producer-side entries from `[Loaded ...]` lines or, as a fallback, the header `java.class.path`)

### Parse diagnostics

- hasParseError
- parseErrors
- logMessages

### Log completion

- parseCompleted (the model contains the `<hotspot_log_done>` tag; false does not imply hasParseError)

### Hidden-class information

- hiddenClassWarningNeeded
- hiddenClassWarning

### Split-log information

- headerLines
- classLoaderLines
- compilationLines
- assemblyLines

## 5. What is NOT currently exposed

JITWatch parses substantially more information than the current JIT Observatory report contains.

The following areas are not currently persisted as report sections.

### JIT statistics

Not currently exposed:

- aggregate JIT statistics;
- compilation counts by compiler;
- C1/C2/C2N counts;
- OSR statistics;
- total compile time;
- native byte statistics;
- modifier statistics.

### JIT event timeline

Not currently exposed:

- queue events;
- C1 compilation events;
- C2 compilation events;
- C2N events;
- task events;
- event timestamps as a report timeline.

### Compiler threads

Not currently exposed:

- compiler thread information;
- per-thread compilation statistics;
- largest nmethod / bytecode information;
- compiler-thread timing.

### Code cache

Not currently exposed:

- code-cache events;
- compilation/sweeper/cache-full events;
- code-cache addresses and sizes.

### Compilation details

Not currently exposed:

- individual Compilation objects;
- queued/compiled attributes;
- compilation kind;
- OSR BCI;
- compiler thread;
- native/entry addresses;
- compilation timestamps;
- bytecode and compilation metadata.

### Parse-tree / optimization details

Not currently exposed:

- individual HotSpot XML tag records;
- parse, bc, call, inline_success, inline_fail, etc. as typed report records;
- inlining decisions;
- branch profiles;
- intrinsics;
- dependencies;
- allocation elimination;
- lock elimination;
- optimizer observations;
- late inlining;
- nested JVM scopes;
- register-allocation information;
- optimization comments.

### Assembly

The current report records the count of assembly lines, but does not persist the complete JITWatch disassembly model.

The following are therefore not currently part of the report:

- decoded assembly instructions;
- basic blocks;
- safepoints;
- assembly annotations;
- optimized virtual-call annotations.

## 6. Current coverage boundary

The current implementation should be understood as:

~~~text
                    JITWatch 1.7.0
                          |
          +---------------+----------------+
          |                                |
          v                                v
   Parser / model metadata          detailed JIT model
          |                                |
          v                                X
     ParserInfo                     not yet persisted
          |
          v
     AnalysisReport
          |
          v
      report.json
          |
          v
      REST API
~~~

Therefore:

> **JIT Observatory currently has metadata-level JITWatch coverage, not full JITWatch model coverage.**

This is intentional for the current 0.0.1-alpha milestone.

## 7. Why the current scope is intentional

The project is currently establishing the persistence and API foundation before adding richer JIT analysis.

The current sequence is:

1. reliably parse HotSpot logs with JITWatch;
2. capture parser/environment metadata;
3. persist the report as a Java object file;
4. expose stable REST endpoints;
5. build the frontend against that API;
6. add richer JIT-specific report sections.

This avoids prematurely freezing a large storage schema before the exact frontend/report requirements are understood.

## 8. Planned JITWatch coverage

The next report sections can be added incrementally.

Likely future areas:

~~~text
ParserInfo
JITStats
CompilationSummary
CompilationDetails
JITEventTimeline
CompilerThreads
CodeCache
Inlining
Bytecode
Assembly
TagCoverage
~~~

These should be added as fields on the report model. During alpha the serialized layout changes with the model; existing
report files are not migrated.

## 9. JITWatch version constraint

The current project uses:

~~~text
com.chrisnewland:jitwatch:1.7.0
~~~

with the local artifact:

~~~text
lib/jitwatch-ui-1.7.0-shaded-win-x64.jar
~~~

The dependency is currently a Maven system-scope dependency and is Windows-specific.

Consequently, this document describes the behavior of the current JITWatch 1.7.0 integration, not a generic
compatibility promise for arbitrary JITWatch releases.

## 10. Verification principle

When extending JITWatch coverage, each new report section should have:

1. a clearly identified JITWatch source;
2. a domain representation;
3. a Java-serializable domain representation;
4. a domain serialization round-trip test;
5. API DTO/API-contract changes where the information becomes externally visible.

The goal is not to claim "100% JITWatch coverage" prematurely.

The meaningful metric is:

> **Which JITWatch data is intentionally represented by the current JIT Observatory report contract?**
