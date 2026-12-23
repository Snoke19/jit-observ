# HotSpot LogCompilation Records, Identity and Correlation

**Research-only report for JIT-Observe.** No code was changed. Source references and line numbers below refer to the
exact shallow checkouts listed in §2. The four update-branch checkouts are representative snapshots, not every update
release or vendor build. Exact logging varies by version, flags, compiler, and runtime path.

## 1. Executive summary

HotSpot emits more than compilation-task records. The logs include compilation queue/task/install records, task-nested
compiler diagnostics, and independent runtime/lifecycle records. The same tag name can have different meanings by
structural context: `uncommon_trap` emitted by C2 during compilation is nested task diagnostic metadata; runtime
`uncommon_trap` is a separate timestamped record with nmethod identity and `jvms` scope children.

For normal product HotSpot builds, `compile_id` is the strongest practical join key across task queue/task completion,
installed `nmethod`, runtime trap/deoptimization records, and the older `make_not_entrant` lifecycle record. It is
assigned by CompileBroker from a session-wide counter (with a debug-only OSR counter option in older releases), not
derived from a method name. It is not a cross-session identifier. Store it in a session-scoped namespace and preserve
raw values. Confirm uniqueness in the actual file before treating it as a database key, especially for non-product
builds, truncated/mixed logs, or vendor variants.

The user-observed record is verified in OpenJDK 8u, 11u, and 17u source: `make_not_entrant` is emitted for both
not-entrant and zombie target states, with `zombie='1'` only for the zombie transition. The record includes nmethod
identity (`compile_id`, `compile_kind`, `compiler`, optionally `level`) and `stamp`. The JDK 21u emitter inspected no
longer writes the zombie attribute and has a simpler not-entrant transition path. Thus the exact sample is
version-dependent, not a schema to universalize. Zombie does **not** mean memory was already reclaimed.

JIT-Observe should preserve every record and structural parent, then create explicit associations only where
source-backed identifiers support them. `compile_id` joins compilation/nmethod identity records; nested task dictionary
IDs are local to that task; `thread` identifies the logging/runtime thread, not a method; timestamps order records but
do not prove causal association. When the ID or method identity is absent, leave the association unknown.

## 2. Methodology and inspected versions

Inspected source repositories: `openjdk/jdk8u`, `jdk11u`, `jdk17u`, and `jdk21u`, each shallow-cloned at the current
default branch HEAD during this investigation:

| Label | Checkout commit                            | Main relevant path layout  |
|-------|--------------------------------------------|----------------------------|
| 8u    | `6600b275d35eca9bee9c8a2ddcbbc09046649e5b` | `hotspot/src/share/vm/...` |
| 11u   | `218784131746c691f07e733c22c4f5f49a362d99` | `src/hotspot/share/...`    |
| 17u   | `fc0500fdcd9a31d4c7292a2fc98a5e68ade21e4a` | `src/hotspot/share/...`    |
| 21u   | `125d88950606beb4fedae0721a422ec5a352c1e4` | `src/hotspot/share/...`    |

Primary evidence is HotSpot emission code (`xmlStream`/`CompileLog` callsites), CompileBroker ID assignment, nmethod
state code, and runtime deoptimization code. This was targeted source inspection, not a full audit of all compiler
emitters or all JDK vendors. No JDK 8/11/17/21 runtime logs were generated here. JITWatch 1.7 source is used only in §9
as a parser comparison.

**Evidence vocabulary:** “Confirmed” means a source callsite emits or constructs the record/identifier; “conditional”
means dependent on runtime path, flag, or compiler; “not established” means this audit did not find enough source
evidence.

## 3. Record catalogue

“Top-level” below means a record in the XML log stream outside the `<task>` subtree; all are still children of the
document root. A tag nested inside `<task>` is part of that compilation’s diagnostic/task tree.

| Record                                                                                  | Context and emitter                                                                                                                                                                                                                                                        | Attributes/identity evidenced by source                                                                                                                                                                         | Meaning and association                                                                                                                                                                                                      |
|-----------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `task_queued`                                                                           | Top-level. 8u: `hotspot/src/share/vm/compiler/compileBroker.cpp:567`; 11u: `src/hotspot/share/compiler/compileTask.cpp:352`; 17u `:360`; 21u `:339`                                                                                                                        | Compile task data; queue emitter writes method and task identity/timing in surrounding code                                                                                                                     | Compilation request queued. Method + compile ID when available; no nmethod exists merely because it queued.                                                                                                                  |
| `task`                                                                                  | Top-level wrapper opened by CompileBroker/CompileTask. 8u `hotspot/src/share/vm/compiler/compileBroker.cpp:589`; 11u `compileTask.cpp:374`; 17u `:378`; 21u `:357`                                                                                                         | `compile_id`, `method`, compile kind/OSR/compiler/level attributes as applicable; nested `<task_done>`                                                                                                          | One compilation task and its diagnostic tree. Nested children inherit task context; task header can identify method and compilation.                                                                                         |
| `task_done`                                                                             | Nested inside `<task>`. 8u `compileBroker.cpp:596-610`; 11u `compileTask.cpp:381-408`; 17u `:385-413`; 21u `:364-391`                                                                                                                                                      | `success`, `nmsize`, `count`, `stamp` in these emitters; compile ID inherited from parent task                                                                                                                  | Completion result for that task, not by itself an nmethod lifecycle event. Parent gives exact task ID.                                                                                                                       |
| `nmethod`                                                                               | Top-level. 8u `hotspot/src/share/vm/code/nmethod.cpp:966-984`; 11u `src/hotspot/share/code/nmethod.cpp:804-823`; 17u `:943-962`; 21u `:950-969`                                                                                                                            | `log_identity`: compile ID, compile kind, compiler, tiered level; `entry`, `size`, `address`; nested method record; stamp                                                                                       | Installed compiled method record. Direct compile ID and method; address/entry describe code location for that installation.                                                                                                  |
| `make_not_entrant`                                                                      | Top-level state record from `nmethod::log_state_change`. 8u `hotspot/src/share/vm/code/nmethod.cpp:1407-1422`; 11u `src/hotspot/share/code/nmethod.cpp:1117-1132`; 17u `:1341-1356`; 21u `:1301-1310`                                                                      | Thread, identity (`compile_id`, `compile_kind`, `compiler`, tiered `level`), timestamp; 8u/11u/17u additionally output `zombie='1'` when state is zombie                                                        | Nmethod state transition. No Java method name in this identity helper; join to nmethod by compile ID within the session. In 8/11/17, same tag can signal zombie via flag. JDK21 source does not emit that flag at this site. |
| `make_unloaded`                                                                         | Top-level in older implementations when nmethod state becomes unloaded. 8u same method `nmethod.cpp:1411-1414`; 11u `:1121-1124`; 17u `:1345-1348`; not in inspected JDK21 emitter                                                                                         | Thread and identity/stamp in older path                                                                                                                                                                         | Distinct unloading-related lifecycle record; do not silently normalize it to `make_not_entrant`. JDK21 transition logging changed.                                                                                           |
| `uncommon_trap` (compiler/task)                                                         | Nested in task tree. C2 `GraphKit::uncommon_trap`: 8u `hotspot/src/share/vm/opto/graphKit.cpp:2045+`; 11u `src/hotspot/share/opto/graphKit.cpp:2099+`; 17u `:2118+`; 21u `:2120+`                                                                                          | BCI/reason/action/debug details; task context supplies compilation; nested parse dictionary and phase tree                                                                                                      | Compiler diagnostic describing a trap point/request inserted while compiling. Does not itself prove runtime execution of the trap.                                                                                           |
| `uncommon_trap` (runtime)                                                               | Top-level event with child `jvms` records, emitted from runtime deoptimization code. 8u `hotspot/src/share/vm/runtime/deoptimization.cpp:1381-1446`; 11u `src/hotspot/share/runtime/deoptimization.cpp:1658-1736`; 17u `:2051-2134`; 21u `:2133-2219`                      | Thread, trap reason/action request, nmethod identity, stamp; runtime counters/state and optional speculation/unresolved metadata; child `jvms` with BCI+method scopes                                           | Actual runtime uncommon-trap handling path. Can associate to nmethod by compile ID when emitted; jvms identifies inlined method/BCI stack context. It is not the nested compile-time record.                                 |
| `deoptimized`                                                                           | Top-level runtime record. 8u `hotspot/src/share/vm/runtime/thread.cpp:2686-2699` emits a simple element when walking a frame marked for deopt. 11u `src/hotspot/share/runtime/deoptimization.cpp:1350-1359`; 17u `:1726-1735`; 21u `:1773-1782` emit richer frame records. | 8u: thread name and `compile_id` (or `-1` if no nmethod); that callsite does not write a stamp. 11u/17u/21u: thread ID, reason, PC, compiled-method identity and nested `jvms` chain; runtime XML stream stamp. | Deoptimization of a compiled frame; 8u form has conditional compile-ID correlation but less context; later form has compiled-method identity. Distinct from task trap metadata and invalidation. Emission/schema varies.     |
| `eliminate_allocation`                                                                  | Nested task diagnostic from C2 macro expansion. 8u `hotspot/src/share/vm/opto/macro.cpp:1009+`; 11u `src/hotspot/share/opto/macro.cpp:1135+`; 17u `:1052+`; 21u `:1053+`                                                                                                   | Diagnostic type and related task-local context                                                                                                                                                                  | Allocation elimination diagnostic inside compilation task; not a runtime event and not independently a method-level history.                                                                                                 |
| `sweeper`                                                                               | Top-level aggregate from code cache sweeper. 8u `hotspot/src/share/vm/runtime/sweeper.cpp:665`; 11u `src/hotspot/share/runtime/sweeper.cpp:800`; 17u `:652`; 21u targeted search did not locate same literal emitter                                                       | `state`, traversals and aggregate sweep statistics in version-specific emitter                                                                                                                                  | Global sweeper/code-cache activity; generally no single compile ID or method identity. JDK21 absence from targeted search is not proof of no equivalent revised logging.                                                     |
| `code_cache_full`                                                                       | Top-level, CompileBroker. 8u `hotspot/src/share/vm/compiler/compileBroker.cpp:2141`; 11u `src/hotspot/share/compiler/compileBroker.cpp:2306`; 17u `:2469`; 21u `:2410`                                                                                                     | Cache/compiler diagnostic fields in event body; inspect version’s full callsite                                                                                                                                 | Global code-cache pressure/compilation state, not proof a particular nmethod was removed.                                                                                                                                    |
| `start_compile_thread`                                                                  | Top-level startup record. JITWatch fixtures confirm schema; current OpenJDK emitter not fully audited in this research                                                                                                                                                     | thread/name/process/stamp in common logs                                                                                                                                                                        | JVM compiler-thread/session context; not method or compilation identity by itself.                                                                                                                                           |
| `hotspot_log_done`                                                                      | No exact emission string found in inspected OpenJDK 8u/11u/17u/21u source. JITWatch handles the tag if present.                                                                                                                                                            | Unknown/version or producer specific                                                                                                                                                                            | Do not claim HotSpot emits this exact name in all listed versions. It may be parser-specific, external, or a variant record.                                                                                                 |
| `method`, `klass`, `type`, `jvms`, `bc`, `phase`, `parse`, `call`, inline decision tags | Primarily nested task structures; helper `xmlStream` dictionary methods and compiler diagnostic callsites                                                                                                                                                                  | Task-local IDs, descriptor/name/signature, BCI, profile/type data; fields vary                                                                                                                                  | Compiler context, inlining/profile/bytecode diagnostics. Task-local IDs only resolve within their task dictionary. Not generally standalone global IDs.                                                                      |
| `observe`                                                                               | Nested compiler diagnostic where emitted; e.g. selected action/decision observations                                                                                                                                                                                       | Name-specific diagnostic attributes                                                                                                                                                                             | Preserve as raw task record; no universal runtime-event semantics.                                                                                                                                                           |

The catalog focuses on requested/high-value categories, not every XML name. Emission is conditional: compiler decisions
and diagnostics depend on compiler and path; runtime trap/deoptimization records require those events; XML details can
change across update releases.

## 4. Identifier semantics

### `compile_id`

CompileBroker assigns the ID when creating compilation tasks. 8u
`hotspot/src/share/vm/compiler/compileBroker.cpp:1526-1558` explicitly describes serialized IDs for compilation requests
and separate OSR IDs only under a develop/debug flag. 11u `src/hotspot/share/compiler/compileBroker.cpp:1482-1511`, 17u
`:1633-1662`, and 21u `:1583-1612` show the same default single atomic counter for product builds; debug-only
`CICountOSR` can route OSR IDs through a separate counter. In 21u native compilation can also use a separate counter
when the develop option `CICountNative` is enabled.

Implications:

- **Within an ordinary product JVM session:** IDs are allocated by a shared CompileBroker counter across regular
  compilation requests, so they are the primary task/nmethod correlation key. Different compilers/levels do not create
  separate normal namespaces.
- **OSR:** OSR is a kind/entry distinction on the compilation; normal production IDs share the counter. `compile_kind`
  /OSR BCI distinguish OSR context. Debug counting options can change the namespace behavior.
- **Recompilation:** a new request receives a new ID; the method can therefore have multiple compilation IDs over its
  lifetime.
- **C1/C2:** IDs identify requests, not a compiler. Compiler/level are separate metadata. Tiered compile levels can
  yield multiple IDs for a method.
- **C2N/native stubs:** `c2n` is a compile kind for a native wrapper/stub, not proof that the same Java body has been
  optimized as an ordinary Java nmethod. Preserve compile kind and method identity. IDs remain task/nmethod IDs where
  assigned.
- **Session scope:** counter initialization belongs to a HotSpot process. Same numeric value in two JVM logs is not a
  cross-session join key. Namespace as `(session_id, compile_id)`.
- **Missing/zero:** logging can be incomplete/truncated; some debug filtering paths return ID `0`. Do not coerce missing
  ID to zero or treat zero as a safe unique key.
- **Multiple records:** queue/task/task_done/nmethod and lifecycle/runtime records can repeat the same ID because they
  describe one compile request or its generated nmethod. Preserve record identity separately from compilation identity.

Source proves allocator behavior in these configurations, not every vendor fork or all JVMCI hosted compilation cases.
Validate actual log uniqueness and duplicate IDs before enforcing a unique constraint.

### `method`

Top-level `nmethod` calls `xtty->method(method())` after writing nmethod identity (8u nmethod.cpp:982-983; 11u:821-823;
17u:960-962; 21u:967-969). Task headers similarly carry method information. Runtime records may carry method scope
records under `jvms`. These are useful method references, but may differ in role: compilation root method versus
inlined/deoptimized frame method. Preserve scope/role and do not collapse all `jvms` methods into the root method.

### Task-local dictionary IDs (`method id`, `klass id`, `type id`)

These IDs index dictionary elements inside the task structure. They are local references used by nested parse/compiler
records. They are not global method IDs, and must be resolved only against the dictionary associated with their
enclosing task. The same numeric ID can be reused in a different task.

### `thread`

A VM thread identifier identifies the thread associated with queue/runtime/state activity (emission varies by tag). It
is not a method or compilation key. Compiler-thread IDs can associate work/thread context conditionally, but compilation
may be queued on one thread and executed/logged by another. Never use thread ID alone to join records.

### `stamp`

A log-relative timestamp emitted by `xmlStream::stamp()` at record emission. Useful for ordering and elapsed-time
display; not a unique identifier and not a causal key. Different records can share rendered stamp precision; concurrent
event emission and formatting precision mean ordering by stamp can be ambiguous. Preserve file order as a separate order
signal, but do not infer causation solely from adjacency.

### `compiler`, `level`, `compile_kind`

Descriptive dimensions, not unique identifiers. `log_identity` writes compile ID + compile kind + compiler + tiered
level (8u nmethod.cpp:943-952; 11u:783-791; 17u:913-920; 21u:920-927). They help validate a compile-ID join and
distinguish standard/OSR/C2N/tiers; they are not sufficient alone to identify a task.

### `address` and `entry`

`nmethod` record writes `entry=code_begin()` and `address=this` plus `size` (8u nmethod.cpp:966-984; equivalent cited
above for later versions). These identify a code blob location at that time, not a durable identity across
reclamation/reuse. `make_not_entrant` does not include address in the inspected emitter. Use compile ID for relation to
the lifecycle record, retain addresses as evidence, and treat address joins as time/session-scoped secondary checks.

## 5. Correlation matrix

Legend: **G** source-backed direct identity; **C** conditional on the listed field/context; **H** heuristic (do not use
as authoritative join); **U** unsupported. Session is implicit for all IDs and must be stored explicitly.

| Record                  | Java method                                             | Compilation                                 | NMethod                                                            | JVM/session | Task context                     | Notes                                                              |
|-------------------------|---------------------------------------------------------|---------------------------------------------|--------------------------------------------------------------------|-------------|----------------------------------|--------------------------------------------------------------------|
| `task_queued`           | G when method signature emitted/resolved                | G by its compile ID                         | U (not yet installed)                                              | G           | n/a                              | Creates/announces request.                                         |
| `task`                  | G from task method attribute                            | G by task compile ID                        | C: resulting nmethod if success and same ID                        | G           | G: parent for all nested records | Failed/aborted task may have no nmethod.                           |
| `task_done`             | C through parent task method                            | G through enclosing `<task>`                | C if successful installation appears                               | G           | G                                | Do not join by task_done attributes alone when parent absent.      |
| `nmethod`               | G via nested method record                              | G via compile_id                            | G: this record defines generated nmethod                           | G           | n/a                              | Method and compilation are explicit.                               |
| `make_not_entrant`      | C via matching nmethod compile ID, then its method      | G if compile_id present and session matches | G via compile ID                                                   | G           | n/a                              | No direct method name in emitter; zombie is version-specific flag. |
| Runtime `uncommon_trap` | G/C via `jvms` scope records                            | C via nmethod identity/compile ID           | G/C: `nm->log_identity` identifies trapping nmethod                | G           | n/a                              | Distinguish top frame and inline scopes.                           |
| Task `uncommon_trap`    | C via task-local method dictionary ID and parse context | G through parent task                       | C: parent compilation’s speculative trap site, not execution proof | G           | G                                | No timestamped runtime occurrence implied.                         |
| `deoptimized`           | G/C via `jvms` chain                                    | C via compiled-method `log_identity`        | G/C by that identity                                               | G           | n/a                              | Emitted in 11/17/21 source, not confirmed 8u emitter.              |
| `eliminate_allocation`  | C from task-local data                                  | G via parent task                           | C: diagnostic related to compilation result                        | G           | G                                | Compiler diagnostic, not runtime event.                            |
| `sweeper`               | U                                                       | U                                           | U for individual code blob                                         | G           | n/a                              | Aggregate code-cache activity only.                                |
| `code_cache_full`       | U                                                       | U                                           | U                                                                  | G           | n/a                              | Global pressure/event.                                             |
| `start_compile_thread`  | U                                                       | U                                           | U                                                                  | G           | C thread context                 | Thread identity only.                                              |
| `hotspot_log_done`      | U                                                       | U                                           | U                                                                  | U/C         | U                                | Emitter not confirmed in inspected versions.                       |
| Task dictionary records | C within task                                           | G through parent task                       | C via task’s compile ID                                            | G           | G                                | Dictionary IDs are local, never global keys.                       |

No timestamp-proximity join is promoted to guaranteed. A method-name equality join between compilations is only
method-history grouping, not compilation identity.

## 6. Ordering and lifecycle

### Compilation task lifecycle

The common path is queue → task body → task_done → optional installed nmethod. It is not an invariant: a task can fail,
be unloaded, be filtered, or the log can be truncated; the `task_done` emitter is conditional in 11u+ when the task is
not unloaded (`compileBroker.cpp:268` in cited versions). `nmethod` is emitted at installation. Its presence does not
prove the log contains all preceding task records.

The compile ID is generated on task creation; output from multiple compiler threads can interleave. `ttyLocker` protects
some individual XML records, not a globally single-threaded lifecycle narrative. A record can therefore be present
without an earlier record in the file or a task body due to logging conditions/truncation. A proper correlator should
tolerate orphaned records.

### Runtime and nmethod lifecycle

- `uncommon_trap` runtime record indicates a runtime trap path and includes nmethod identity in audited versions; it is
  not the same as task-nested trap metadata.
- `deoptimized` identifies deoptimization of a compiled frame in JDK 11/17/21 emission examined; deoptimization is not
  automatically the same as invalidating every nmethod associated with a method.
- `make_not_entrant` records the nmethod state change. Source comments in newer nmethod implementations state that
  future entry is prevented, while existing activations may finish or may require separate deoptimization.
- In JDK 8/11/17, a transition whose target state is zombie is logged using `<make_not_entrant zombie='1' .../>`; not a
  separate `<make_zombie>` tag in that path. It does not assert memory already freed.
- Sweeper events are aggregate. Physical purge/reclamation is not established as a per-nmethod `LogCompilation` XML
  record by this version review.

This is not a guaranteed chain
`task_queued → task → task_done → nmethod → deoptimized → not entrant → zombie → reclaimed`. Each item has distinct
triggers, optionality, and identifiers. One method can have several independent compile IDs (normal/OSR, multiple
levels/recompiles), and invalidation applies to an individual nmethod, not an abstract Java method forever.

### Timestamps and file ordering

`stamp` provides event time relative to log base. It is valuable for display and ordering but cannot prove causality or
identify a record. Same visible stamp values are possible due to precision; concurrent records may interleave. Preserve
both numeric timestamp and original document sequence. If timestamps conflict or a record is orphaned, do not fabricate
a link.

## 7. Detailed `make_not_entrant` and observed zombie flag

The provided record:

```xml
<make_not_entrant thread='12' compile_id='342' compiler='c2'
                  level='4' zombie='1' stamp='1.310'/>
```

matches the source-emission pattern in the inspected 8u/11u/17u branches (field order may vary). In each,
`nmethod::log_state_change()` chooses the string ` zombie='1'` when `_state == zombie`, writes the tag name
`make_not_entrant`, then invokes `log_identity()` and `stamp()`:

- 8u `hotspot/src/share/vm/code/nmethod.cpp:1407-1422` (also `make_not_entrant_or_zombie` path around `:1430+`).
- 11u `src/hotspot/share/code/nmethod.cpp:1117-1132`.
- 17u `src/hotspot/share/code/nmethod.cpp:1341-1356`.

`log_identity()` supplies `compile_id`, `compile_kind`, compiler and tiered `level` (refs in §4). Thus `compile_id=342`
correlates the record with the nmethod record for that compilation in the same JVM session, provided the log is not
mixed/truncated and the ID is valid. The transition record does not directly contain the Java method name; resolve it
through the associated nmethod record.

**Version difference:** JDK21u `nmethod::log_state_change()` at `src/hotspot/share/code/nmethod.cpp:1301-1310` writes
`make_not_entrant`, thread, identity, and stamp without the zombie flag at that callsite. Do not conclude JDK21 emits
`zombie='1'` from this checked source. Conversely, do not dismiss an observed 8u/11u/17u record: that exact flag is
source-confirmed there.

`zombie='1'` means the logged target nmethod state is zombie in the older source path. It does **not** mean purge has
run or native memory has been reclaimed. Use a state transition timestamp and later explicit purge evidence only if an
actual source/version-specific record exists. Sweeper aggregate statistics cannot identify which nmethod was physically
reclaimed.

A `<make_not_entrant>` record without `zombie='1'` is emitted for the ordinary not-entrant state in 8u/11u/17u. JDK21
emitter always uses this tag at the inspected site and does not expose the old zombie distinction in this XML call. Raw
attributes must be preserved; do not drop `zombie` when present.

## 8. Method, compilation and nmethod cardinality

- **Java method → compilation attempts:** one-to-many. HotSpot allocates a new compile ID for a new request;
  recompilation is a new compilation ID.
- **Method → nmethods over time:** one-to-many; compilation levels and normal/OSR entry forms can coexist or replace
  each other over time. A method name alone cannot identify a particular code version.
- **Compilation request → nmethod:** commonly one successful install for a request and compile ID, but may be absent on
  failure/abort and should be modeled as optional. C2N/native-wrapper kinds must remain distinct from normal Java body
  compilations.
- **OSR vs normal:** distinguish by compile kind/OSR BCI, even if method signature is identical.
- **Nmethod → lifecycle records:** one nmethod may have multiple state records over time (and unloading/transition
  paths); each event should be separate. Do not merge events solely because tag name matches.
- **Method → active code versions:** potentially multiple nmethods at different levels/entry kinds; exact simultaneous
  validity depends on VM state. The log is a sequence of records, not a guaranteed full snapshot.
- **Compilation ID across sessions:** not unique globally. Scope it to the log/session. Address can be reused after
  reclamation and is not a durable substitute.

## 9. Minimal JIT-Observe correlation model

Keep this deliberately small and evidence-oriented:

```text
LogSession
  sessionId
  jdkVersion/build metadata
  ordered RawRecord[]

RawRecord
  recordId                 // unique ingestion key
  tagName
  rawAttributes: Map<String,String>
  parentRecordId?          // XML parent; preserves top-level vs task nesting
  sequenceNumber
  stampSeconds?            // parsed value, if present
  rawStamp?
  methodRef?               // resolved only when evidence identifies it
  compileId?               // original value, session scoped
  compileKind?, compiler?, level?, thread?, address?, entry?

Compilation
  sessionId + compileId
  methodRef?
  taskQueuedRecord?, taskRecord?, taskDoneRecord?, nmethodRecord?

NMethod
  sessionId + compileId (when source provides it)
  methodRef?
  address?, entry?, compileKind?, compiler?, level?
  lifecycleRecordIds[]
```

Avoid creating a record object per every possible tag category. Preserve generic raw records first; build typed
projections only for records with verified semantics. `parentRecordId` matters: a task-nested `uncommon_trap` is not
interchangeable with a top-level runtime `uncommon_trap`.

### Join policy

1. Establish `LogSession` before correlating. Never join IDs across sessions.
2. Use `(sessionId, compile_id)` as the primary compilation/nmethod key when present and unambiguous. Preserve original
   string and parse status.
3. A top-level `nmethod` provides explicit method and compilation identity; attach its record to that compilation and
   represent installed code.
4. A top-level `make_not_entrant` with matching compile ID attaches to that nmethod/compilation; resolve method through
   the nmethod record. If no match, keep it as a session-level orphan lifecycle record.
5. `task_done` derives compilation identity from its structural parent `<task>`, not a timestamp join.
6. Nested tags inherit compilation/task context through parent IDs. Resolve dictionary IDs only inside that task’s
   dictionary.
7. Runtime trap/deoptimized records use their compile identity where present, and retain every `jvms` frame/method
   scope. Do not conflate root nmethod method with inlined frame method.
8. For a record with no ID/method reference, keep it unassociated (but session and sequence remain known). `thread`,
   timestamp, compiler level, or method-name similarity alone is not enough for an authoritative join.

## 10. JITWatch comparison (brief)

JITWatch 1.7 stores queue/task/nmethod/task_done in a per-method `Compilation` using method resolution plus compile ID
(`AbstractLogParser.java:544-610,674-710`). Nested task tags remain accessible through the stored Task. It projects
selected queue/nmethod records to `JITEvent` and aggregate sweeper/cache-full tags to `CodeCacheEvent`.

Its HotSpot dispatcher does not include `make_not_entrant`, runtime `deoptimized`, or a top-level runtime
`uncommon_trap` branch in the inspected switch (`HotSpotLogParser.java:361-411`); those records are not retained as
generic top-level raw records. Thus HotSpot provides identity/correlation fields that JITWatch could use, but its model
does not preserve those records. JIT-Observe parsing original XML can preserve and correlate them using the explicit
session-scoped `compile_id`, while retaining unassociated records when IDs are missing.

JITWatch source refs: `core/src/main/java/com/chrisnewland/jitwatch/parser/hotspot/HotSpotLogParser.java:361-411`;
`core/src/main/java/com/chrisnewland/jitwatch/parser/AbstractLogParser.java:544-610,626-672,674-710`;
`core/src/main/java/com/chrisnewland/jitwatch/model/Compilation.java`;
`core/src/main/java/com/chrisnewland/jitwatch/model/Tag.java:23-40,142-150`.

## 11. Open questions and evidence gaps

- JDK21u’s old zombie XML attribute is absent from the inspected state logging callsite. Need an actual JDK21 log and
  history/diff to determine whether the semantic zombie state was removed, represented elsewhere, or simply no longer
  logged in `LogCompilation`.
- `hotspot_log_done` was not found as an OpenJDK emitter in the inspected trees. Confirm against actual logs/JITWatch
  parser input before treating it as a HotSpot event.
- This report does not exhaustively enumerate every compiler diagnostic (`inline_fail`, intrinsics, dependency/profile
  records) or vendor-specific XML tag.
- Product-build `compile_id` allocator source supports session-wide uniqueness for normal CompileBroker requests; debug
  flags and nonstandard compiler paths may differ. Validate actual files for duplicate IDs and preserve
  namespace/source.
- Runtime record ordering and exact attribute sets should be tested against generated logs from each target JDK build.
  Source establishes emitter semantics but not every operational configuration.
- No per-nmethod physical reclamation XML event was established in these version checks. Do not infer reclamation from
  Zombie or sweeper aggregate data.

## References by inspected OpenJDK snapshot

### JDK 8u (`6600b275d35eca9bee9c8a2ddcbbc09046649e5b`)

- `hotspot/src/share/vm/compiler/compileBroker.cpp:567,589,596-610,1526-1558` — queue/task/task_done and ID assignment.
- `hotspot/src/share/vm/code/nmethod.cpp:943-953,966-984,1407-1422` — identity, nmethod install record,
  not-entrant/zombie XML.
- `hotspot/src/share/vm/runtime/deoptimization.cpp:1381-1446` — runtime uncommon trap output.
- `hotspot/src/share/vm/runtime/thread.cpp:2694` — deoptimized-looking XML output path; exact runtime context requires
  further verification.
- `hotspot/src/share/vm/runtime/sweeper.cpp:665` — sweeper record.
- `hotspot/src/share/vm/compiler/compileBroker.cpp:2141+` — code cache full.
- `hotspot/src/share/vm/opto/graphKit.cpp:2045+` — task-nested C2 uncommon trap.
- `hotspot/src/share/vm/opto/macro.cpp:1009+` — eliminate allocation diagnostic.

### JDK 11u (`218784131746c691f07e733c22c4f5f49a362d99`)

- `src/hotspot/share/compiler/compileTask.cpp:352,374,381-408`; `compileBroker.cpp:1482-1511`.
- `src/hotspot/share/code/nmethod.cpp:783-791,804-823,1117-1132`.
- `src/hotspot/share/runtime/deoptimization.cpp:1350-1359,1658-1736`.
- `src/hotspot/share/runtime/sweeper.cpp:800`; `src/hotspot/share/compiler/compileBroker.cpp:2306+`.
- `src/hotspot/share/opto/graphKit.cpp:2099+`; `src/hotspot/share/opto/macro.cpp:1135+`.

### JDK 17u (`fc0500fdcd9a31d4c7292a2fc98a5e68ade21e4a`)

- `src/hotspot/share/compiler/compileTask.cpp:360,378,385-413`; `compileBroker.cpp:1633-1662`.
- `src/hotspot/share/code/nmethod.cpp:913-920,943-962,1341-1356`.
- `src/hotspot/share/runtime/deoptimization.cpp:1726-1735,2051-2134`.
- `src/hotspot/share/runtime/sweeper.cpp:652`; `compileBroker.cpp:2469+`.
- `src/hotspot/share/opto/graphKit.cpp:2118+`; `src/hotspot/share/opto/macro.cpp:1052+`.

### JDK 21u (`125d88950606beb4fedae0721a422ec5a352c1e4`)

- `src/hotspot/share/compiler/compileTask.cpp:339,357,364-391`; `compileBroker.cpp:1583-1612`.
- `src/hotspot/share/code/nmethod.cpp:920-927,950-969,1301-1310`.
- `src/hotspot/share/runtime/deoptimization.cpp:1773-1782,2133-2219`.
- `src/hotspot/share/compiler/compileBroker.cpp:2410+`; `src/hotspot/share/opto/graphKit.cpp:2120+`;
  `src/hotspot/share/opto/macro.cpp:1053+`.
