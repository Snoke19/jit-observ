# `<task>` — HotSpot LogCompilation

**Source:** [Notion — `<Task>` — HotSpot LogCompilation](https://app.notion.com/p/427b4f1d34b680028286c915a531d045)

## 1. Definition and purpose

In HotSpot's `-XX:+LogCompilation` XML output, `<task>...</task>` represents one JIT compiler task being executed by a compiler thread.

A task is **one compilation attempt**, not the lifetime of a Java method and not the lifetime of the resulting machine code.

A method can have multiple tasks during one JVM process. For example, it may be compiled first by C1, later by C2, and separately for OSR. Each attempt has its own `compile_id`.

## 2. Relationship to other log records

| Record | Meaning |
| --- | --- |
| `<queued>` / `<queued_task>` | Queue-related record for a compilation request. Exact tag and attributes depend on the HotSpot log format/version. |
| `<task>` | A compiler thread's execution of one compilation request. |
| `<task_done>` | Completion record for that task, including success status and completion metadata. |
| `<nmethod>` | Information about generated/installed native code. It is a separate record, not the closing tag of `<task>`. |
| `<make_not_entrant>` and other code-cache lifecycle records | Runtime lifecycle information for compiled code, where emitted by the JVM version/build. |
| `<uncommon_trap>` | A runtime uncommon-trap event. It is not a compilation phase and is not synonymous with deoptimization of the whole method. |

Correlate records using `compile_id` where the relevant record contains it. Do not assume every related record is nested inside `<task>`, or that every record is present in every log.

**Lifecycle distinction:** successful completion of a compilation task does not mean its generated code remains entrant or valid forever. Compilation execution, native-code installation, and the later runtime lifecycle of an nmethod are separate concerns.

## 3. Compiler threads and concurrency

A task is logged in the compiler-thread context that executes it, commonly represented by a `<compilation_log thread="...">` section.

- The compiler thread performs compilation; it is not necessarily the application thread that caused the request.
- Tasks executed by one compiler thread are serialized by that thread.
- Tasks on different compiler threads can overlap in time.
- Global log order must not be interpreted as proof that all compilation work happened sequentially.

Queue records and task records can be emitted in different logging contexts. Use timestamps and identifiers rather than XML nesting assumptions to reconstruct a timeline.

## 4. Opening `<task>` attributes

The attributes below are emitted by HotSpot's LogCompilation writer, but their presence and exact set vary by JDK version, build, compiler, and compilation mode. Treat absent attributes as unknown/not emitted, not as zero. See the [OpenJDK LogCompilation overview](https://wiki.openjdk.org/spaces/flyingpdf/pdfpageexport.action?pageId=11829268).

| Attribute | Meaning |
| --- | --- |
| `compile_id` | Identifier assigned to a compilation request. It correlates the task with related log records carrying the same ID. It is unique within a JVM log/run, not across separate JVM runs. |
| `compile_kind` | Identifies a special compilation kind when present. `osr` marks On-Stack Replacement; `c2n` marks a C2-to-native wrapper compilation in the referenced format. Standard method-entry JIT compilations commonly omit this attribute. Other values, including AOT-related values, vary by JDK/build. |
| `osr_bci` | Bytecode index at which OSR-compiled code can be entered. It is a bytecode position, typically associated with a loop/back edge, not a source line number. |
| `level` | HotSpot compilation tier. In standard tiered compilation, level 1 is the simplest C1 tier, level 2 is C1 with limited profiling, level 3 is C1 with full profiling, and level 4 is the highest optimizing C2 tier. Read `compiler` as well. Some versions omit `level` for the highest tier. |
| `compiler` | Compiler implementation executing the task, commonly `C1` or `C2`. It identifies the compiler, not the target method's language or framework. |
| `method` | Target method in HotSpot's textual format: declaring class, method name, and JVM method descriptor separated by spaces. |
| `bytes` | Number of bytecodes in the target method's bytecode array. It is not source-file size, generated native-code size, or the combined bytecode size of inlined callees. |
| `count` | Method invocation-counter value sampled when the task starts. It is a compilation heuristic counter, not an exact lifetime call count; concurrent updates and VM resets/adjustments can affect it. |
| `backedge_count` | Not normally an opening `<task>` attribute in the referenced implementation. The back-edge counter is emitted on `<task_done>` when non-zero. |
| `iicount` | Separate interpreter invocation count maintained by HotSpot profiling support. It differs from `count`, can be imprecise due to concurrent updates, and does not count executions that bypass the interpreter. |
| `blocking` | Whether the requesting thread must wait for this task. In the referenced writer it is emitted only when true; absence normally means background/non-blocking compilation. `-Xbatch` or `-XX:-BackgroundCompilation` makes requests wait. |
| `stamp` | Timestamp in seconds relative to JVM startup, recorded when the task-start element is emitted. It is not wall-clock time. |

### Compilation kinds

The exact values depend on the HotSpot version/build.

- **Standard JIT:** ordinary method-entry compilation; `compile_kind` may be absent.
- **OSR:** On-Stack Replacement, represented by `compile_kind="osr"` and an `osr_bci`. It allows entry into compiled code from an already-running method.
- **AOT preload:** some builds/logging paths use `compile_kind="AP"`.
- **AOT:** some builds/logging paths use `compile_kind="A"`.

Do not assume AOT-related values are available or have identical semantics in every JDK release. Confirm them against the target JVM source/version and real logs.

## 5. Closing `<task_done>` attributes

`<task_done>` closes the task and records its outcome. It is a child record inside the task in common LogCompilation output.

| Attribute | Meaning |
| --- | --- |
| `success` | `1` means compilation succeeded; `0` means it failed. A failed task may also contain a `<failure reason="...">` record. |
| `nmsize` | Number of bytes of machine-code instructions produced, based on the resulting nmethod's instruction-content size in the referenced implementation. It is not total Code Cache allocation. |
| `count` | Method invocation-counter value sampled at task completion. It is not an exact count of calls made during compilation. |
| `backedge_count` | Method back-edge counter sampled at task completion. It reflects VM-tracked backward-branch activity, not an exact source-level loop-iteration total. It may be omitted when zero. |
| `inlined_bytes` | Total bytecode count contributed by methods inlined during this compilation. It measures inlined bytecode volume, not the number of inlined methods or generated machine-code bytes. |
| `stamp` | Timestamp in seconds relative to JVM startup, recorded when the task-completion element is emitted. |

A successful `task_done` reports that the compiler task succeeded. Keep task success, nmethod installation, and the later entrant/not-entrant/zombie lifecycle as separate states. See the [OpenJDK LogCompilation overview](https://wiki.openjdk.org/spaces/flyingpdf/pdfpageexport.action?pageId=11829268) and [HotSpot CompileTask logging implementation](https://code.googlesource.com/edge/openjdk/%2B/2fb02bd3b6fc8c66037e3da01a2a69ece1726846/hotspot/src/share/vm/compiler/compileBroker.cpp).

## 6. Simplified XML example

Illustrative only; exact output is not guaranteed across JDK versions.

```xml
<compilation_log thread="CompilerThread0">
  <task compile_id="42"
        method="Example calculate (I)I"
        compiler="C2"
        level="4"
        stamp="1.240">
    <!-- Compilation phases and profiling/optimization details -->
    <task_done success="1"
               nmsize="128"
               stamp="1.260"/>
  </task>
</compilation_log>
```

How to read it:

1. Compiler thread begins executing task `42` at the task's `stamp`.
2. The task targets the shown method and is reported as C2 level 4.
3. Child records document compilation work and its completion.
4. `task_done` reports the outcome and completion timestamp.
5. Other records, such as queue and nmethod records, may exist elsewhere and should be correlated by identifier where possible.

## 7. What happens during a task

Depending on compiler and compilation mode, the log can include records describing:

1. **Parsing:** reading bytecode and building an intermediate representation.
2. **Profiling and call-site decisions:** runtime profile information influencing optimization decisions.
3. **Inlining:** incorporating eligible callees; success/failure records can explain individual decisions.
4. **Optimization phases:** compiler-specific transformations such as devirtualization, escape analysis, allocation elimination, loop optimizations, and range-check elimination.
5. **Code generation:** generating machine code; successful compilation can result in an nmethod being installed.

The precise phases and XML child tags differ between C1, C2, JVM versions, and compilation modes. Do not infer that every listed optimization ran merely because a task exists.

An `<uncommon_trap>` record describes a runtime event associated with speculative assumptions or execution paths. It is a separate runtime event, not a compiler phase that necessarily occurs during every task.

## 8. Counters and profiling metadata

These fields are samples of distinct VM counters taken at specific logging points. They are not a continuous execution trace and must not be added together.

| Counter | Measurement and interpretation |
| --- | --- |
| `count` | Method invocation counter sampled when the task record is written. It is a compilation heuristic counter, not an exact lifetime invocation total. It can be updated concurrently and reset or adjusted by HotSpot. |
| `backedge_count` | Method back-edge counter, associated with backward bytecode control-flow edges (typically loops). It is a hotness signal, not a source-level loop-iteration total. |
| `iicount` | Separate interpreter invocation counter. It estimates invocations observed by the interpreter, is distinct from `count`, and does not represent executions performed entirely in compiled machine code. |

Important cautions:

- Values can be recorded at different points, such as task start and task completion.
- They should not automatically be added together.
- They are not interchangeable and do not necessarily represent total lifetime executions.
- Counter behavior and logging details can vary by JVM version and execution mode.

## 9. Timestamps and timeline interpretation

The `stamp` values in LogCompilation are relative JVM timestamps, not wall-clock time.

- Preserve the original timestamp precision available in the XML.
- Distinguish the task opening timestamp from the `task_done` timestamp.
- Use queue-record timestamps only when those records are present and their semantics are understood.
- Do not label an interval as queue wait or compile duration unless its start and end events are defined and available.
- Parallel compiler threads can overlap, so a method or JVM timeline must support concurrent activity.
- Missing timestamps should remain unknown; do not synthesize event times.

## 10. JDK and logging compatibility

LogCompilation is an implementation-level diagnostic format, not a stable cross-version application protocol.

- Treat optional attributes and records as optional.
- Preserve unknown attributes/records where practical rather than rejecting the log.
- Validate tag names and semantics against target JDK source and representative logs.
- Do not assume AOT, compiler labels, counter fields, or runtime lifecycle events are identical across releases.
- Record JVM vendor, version, and relevant flags alongside analysis results when available.
