# JIT log analysis

## Processing flow

`JitLogAnalyzer` validates the staged input, runs the parser, extracts compiled
methods once, and builds the JSON report from that same method collection.
`SessionService` owns staging, persistence and session state. The JSON report
contains parser information, timeline and code-cache events. The method
collection is persisted separately in SQLite.

`ClassLocationConfigurer.configure` reads the JVM properties in one streaming XML
pass. The path resolvers
handle classpath entries and lambda dumps independently. Missing
producer locations and relative paths produce warnings. The method updates the
supplied JITWatch configuration and returns the locations and warnings for the
report. Java source files are
not resolved or required for analysis. The legacy report field remains readable.
Application and JITWatch warnings are combined in `ParserInfo.warnings`.
Invalid property XML and JITWatch parse errors fail the upload before report extraction.

`SerializedParseExecutor` creates a parser and collector per session. Only the
JITWatch parse is serialized. JITWatch 1.7.0 uses a static HotSpot architecture
field during assembly parsing, so concurrent parses could interfere. Filesystem
resolution, extraction and persistence remain outside the lock.

## Integration and extraction

`CapturingHotSpotLogParser` captures queue and nmethod tags immediately after
JITWatch sets the corresponding stage. JITWatch then emits the event to
`JitWatchEventCollector`. The event itself carries a member and a millisecond timestamp,
but no compile ID. JITWatch also parses stamps using the process default locale.
Capturing the original stage attributes preserves precision and identity even
when multiple events have the same millisecond stamp or the host locale treats
the decimal separator differently. The collector is scoped to one parse.

For event lists without captured stages, `CompilationTimelineExtractor` only
correlates a unique event with a unique candidate for the same member, stage
and millisecond. Ambiguous or unmatched events remain in the timeline with
unknown stage metadata. Events are sorted by timestamp with callback order
as the tie breaker. Compilation-time uncommon traps remain part of compilation
tags; they do not establish that a runtime deoptimization occurred.

`CompiledMethodsExtractor` traverses the JITWatch model and maps compilations
through `CompilationEntryExtractor` and `CompilationTagsExtractor`.
`ClassBytecodeResolver` retains the current class disassembly while traversing
its members. Missing optional bytecode does not fail the analysis. Archive
entry indexes are reused within the parse.

`AnalysisReportFactory` receives the extracted methods explicitly. It has no
lazy cache or persistence dependency. `CompilationEntry` owns its stale-task
reason independently of JITWatch constants.

## Compatibility and limitations

Configured location fields remain part of the existing API contract. Parser
diagnostics are returned without path redaction and may contain server paths.
An unreadable input is reported as a storage failure. Malformed property XML
fails the upload. DTDs and
external XML resources are disabled. Property scanning stops at the end of the
properties block and does not validate the rest of the log.

The parser integration still depends on JITWatch's protected stage setters and
callback order. The real-log regression test exercises this behavior. Runtime
deoptimization events are not collected by this refactoring. J9 and Graal
formats remain unsupported by this build.
