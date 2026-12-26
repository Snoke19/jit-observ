# JIT log analysis

## Processing flow

`JitLogAnalysis` validates the staged input, runs the parser, extracts compiled
methods once, and builds the JSON report from that same method collection.
`SessionService` owns staging, persistence and session state. The JSON report
contains parser information, timeline and code-cache events. The method
collection is persisted separately in SQLite.

`ParserConfigurer.resolve` validates the requested project directory and reads
the required JVM properties in one streaming XML pass. The path resolvers
handle classpath entries and lambda dumps independently. Missing
producer locations are warnings. `applyLocations` transfers the resolved
class locations to the per-parse JITWatch configuration. Java source files are
not resolved or required for analysis. The legacy report field remains readable.

`JitLogParseRunner` creates a parser and collector per session. Only the
JITWatch parse is serialized. JITWatch 1.7.0 uses a static HotSpot architecture
field during assembly parsing, so concurrent parses could interfere. Filesystem
resolution, extraction and persistence remain outside the lock.

## Integration and extraction

`CapturingHotSpotLogParser` captures queue and nmethod tags immediately after
JITWatch sets the corresponding stage. JITWatch then emits the event to
`ParseCollector`. The event itself carries a member and a millisecond timestamp,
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

The JSON field names, SQLite layout and session status rules are unchanged.
Configured location fields remain part of the existing API contract. Parser
diagnostics redact known server paths, while logged locations and raw
compilation attributes still reflect the uploaded log. An unreadable input is
reported as a storage failure. Malformed property XML produces a configuration
warning so JITWatch can still determine the log's parse status. DTDs and
external XML resources are disabled. Property scanning stops at the end of the
properties block and does not validate the rest of the log.

The parser integration still depends on JITWatch's protected stage setters and
callback order. The real-log regression test exercises this behavior. Runtime
deoptimization events are not collected by this refactoring. J9 and Graal
formats remain unsupported by this build.
