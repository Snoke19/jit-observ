# `<task_queued>` — HotSpot LogCompilation

**Source:** [Notion — `<task_queued>`](https://app.notion.com/p/431b4f1d34b6811d9df0d95fb4503fe1)

## 1. Definition and purpose

In HotSpot's `-XX:+LogCompilation` XML output, `<task_queued .../>` records a compilation request when HotSpot adds its `CompileTask` to a compiler queue.

It describes the request at queue-enqueue time, before a compiler thread begins executing it. It is the queue-side counterpart to the later `<task>` record, which marks the start of compiler-thread execution.

A `task_queued` record is normally a standalone, self-closing event, not a container for compiler phases. It does not mean compilation has started or succeeded.

## 2. Relationship to other log records

| Record | Meaning |
| --- | --- |
| `<task_queued>` | Compilation request is inserted into a compiler queue. |
| `<task>` | A compiler thread starts processing the request. |
| `<task_done>` | The compiler task finishes and reports success/failure and completion metadata. |
| `<nmethod>` | Describes generated/installed compiled code; a separate record. |

Correlate `task_queued`, `task`, `task_done`, and `nmethod` using `compile_id` when present. Do not assume they are XML-nested together: queue events are generally emitted in the requesting thread's logging context, while `task` and its compilation details are emitted in the compiler-thread context.

## 3. Opening element attributes

| Attribute / reference | Meaning | Emission |
| --- | --- | --- |
| [`<Task>` — shared task attributes](task.md) | Shared attributes written by `CompileTask::log_task()`. `log_task_queued()` calls this function, so those common attributes are also present on `<task_queued>`. | See the [`<task>` reference](task.md). |
| `stamp` | Timestamp of the queue event, in seconds relative to JVM startup. | Written by `xtty->stamp()` in the latest `log_task_queued()`. |
| `comment` | Reason associated with the compilation request. | Written using `reason_name(_compile_reason)`. |
| `hot_count` | Hotness counter value associated with the queued compilation request. | Written only when `_hot_count != 0`. |

The latest `log_task_queued()` implementation does not call `xtty->method(_hot_method)`, so it does not emit separate hot-method metadata. It also does not write historical fields such as `bytes`, `count`, `backedge_count`, `iicount`, or `compiler` from this queue-event path.

Source: [OpenJDK CompileTask logging implementation](https://github.com/openjdk/jdk/blob/master/src/hotspot/share/compiler/compileTask.cpp), including `CompileTask::log_task_queued()` and shared `CompileTask::log_task()`.

## 4. `comment` values and compilation reasons

The `comment` attribute explains the reason associated with the compilation request. Its vocabulary is not a stable cross-JDK enum.

Historical logs commonly show values such as:

- `count` — request associated with invocation-count hotness.
- Other reason strings depend on the HotSpot version and its `CompileReason` values.

Newer HotSpot source writes `comment` using `reason_name(_compile_reason)`. Preserve unknown values as strings rather than validating against a hard-coded universal list.

## 5. Hot-count metadata

The latest `log_task_queued()` implementation emits `hot_count` when `_hot_count != 0`. It no longer calls `xtty->method(_hot_method)`, so this queue record does not identify a separate hot method.

Do not treat `hot_count` as the target method's `count`; they are distinct fields, and the latest queue-event writer emits only `hot_count` from this pair.

## 6. Child elements

In the standard LogCompilation format, `task_queued` is emitted as a leaf/self-closing element. It does not contain compilation phases, `task_done`, `failure`, or optimization records.

Example shape:

```xml
<task_queued compile_id="1234"
             method="com/example/Worker run ()V"
             stamp="184.300"
             comment="count"
             hot_count="1500"/>
```

Some older implementations may emit additional method metadata while writing the queue event (for example, metadata for a distinct hot/triggering method). Treat such output as version-specific auxiliary metadata, not as a stable nested compilation subtree. Ordinary compilation details belong under the later `<task>` record.

## 7. Timeline interpretation

The `task_queued` timestamp is the queue-insertion time, not the compiler-start time.

When both queue and task-start timestamps are available, the interval

```text
task.stamp - task_queued.stamp
```

can be used as an estimate of time spent waiting between the logged enqueue and start events. Keep the raw timestamps and label the derived value as queue wait; do not call it compilation duration.

The actual compilation interval begins at `<task>` start and ends at `<task_done>`. Compiler threads operate concurrently, so queue and execution events for different tasks can overlap.

If a queue record is absent, do not synthesize its timestamp from the task-start event.

## 8. JDK and logging compatibility

LogCompilation is an implementation-level diagnostic format, not a stable cross-version protocol.

- Attribute presence differs across JDK releases and vendor builds.
- Historical output commonly includes `bytes`, `count`, `backedge_count`, and `iicount`; newer source paths may emit a smaller set.
- `comment` vocabulary changes with the implementation's compilation-reason model.
- `stamp` has not been emitted consistently in every historical version.
- Preserve unknown attributes and values where practical.
- Validate against the source code and a real log from every JDK line intended to be supported.

## 9. Source references

- [OpenJDK LogCompilation overview](https://wiki.openjdk.org/spaces/flyingpdf/pdfpageexport.action?pageId=11829268) — queue records and their relationship to compilation tasks.
- [HotSpot CompileTask logging implementation](https://github.com/openjdk/jdk/blob/master/src/hotspot/share/compiler/compileTask.cpp) — `log_task` and `log_task_queued`.
- [HotSpot CompileBroker implementation](https://github.com/openjdk/jdk/blob/master/src/hotspot/share/compiler/compileBroker.cpp) — queue insertion and the call to `log_task_queued()`.
- [Historical HotSpot queue-record example (PDF)](https://upload.wikimedia.org/wikipedia/commons/c/c4/Understanding_HotSpot_Logs.pdf) — illustrates historical queue attributes including `bytes`, `count`, `backedge_count`, `iicount`, `comment`, and `hot_count`.
