# JITWatch 1.7: Top-Level LogCompilation Tags and Existing API Access

**Purpose:** Answer what a backend can retrieve from JITWatch’s already-parsed model, especially for tags outside
`<task>`. This is source research only; no code or architecture was changed.

**JIT-Observe limitation:** No JIT-Observe source/repository is present in `/home/user`; I cannot verify its current
integration classes, endpoints, serializers, or existing extracted fields. Section 6 states exactly what can and cannot
be concluded. The API examples assume the service already has an `IReadOnlyJITDataModel`/`JITDataModel` from the
completed JITWatch parse.

## 1. Top-level tag processing flow

1. `HotSpotLogParser.parseLogCompilationLines()` iterates log body lines, calls `tagProcessor.processLine(...)`, and for
   each non-null returned tag calls `handleTag(tag)`
   (`core/src/main/java/com/chrisnewland/jitwatch/parser/hotspot/HotSpotLogParser.java:154-174`). Header lines use the
   same pattern (`:96-125`).
2. `TagProcessor.processValidLine()` extracts tag name and attribute substring; it constructs `Task` only for a tag
   named `task`, and generic `Tag` for other tag names
   (`core/src/main/java/com/chrisnewland/jitwatch/core/TagProcessor.java:176-200`). If there is no current open tag, the
   new element becomes the top tag; otherwise it is attached as a child (`:215-237`).
3. For nested tags, TagProcessor attaches child to current parent. When the enclosing task is a `Task`, special
   task-local dictionaries/BCI mappings are also populated (`TagProcessor.java:239-279` and following). The generic
   child Tag remains in that task tree.
4. When a completed top-level tag is returned, `HotSpotLogParser.handleTag()` dispatches by tag name. Implemented
   branches cover writer/version, `task_queued`, `nmethod`, `task`, `sweeper`, `code_cache_full`, end-of-log,
   compile-thread start, VM arguments (`HotSpotLogParser.java:361-411`). `default` is an empty `break` (`:409-410`): no
   generic retention or warning is performed there.
5. Tags are not automatically saved just because TagProcessor created them. The handler must attach/store them. A
   retained `Task` persists through `Compilation`; code-cache tags become `CodeCacheEvent`; the end marker is stored as
   a single field. An unhandled top-level tag becomes unreachable once dispatch finishes, unless another object
   separately retained it.

`Tag` stores name, the source attribute substring, children and parent
(`core/src/main/java/com/chrisnewland/jitwatch/model/Tag.java:23-40`). `getAttributes()` parses the saved substring to a
`Map<String,String>` on demand (`:142-150`). This is generic attribute access on a live/retained Tag, not a global
raw-XML archive.

## 2. Tag-by-tag handling

| Tag outside `<task>`                          | Recognized in HotSpot dispatch?                                  | Resolution / compile association                                                                                 | Persisted after parse?                                                                                       |
|-----------------------------------------------|------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------|
| `make_not_entrant`                            | No switch case                                                   | No member resolution, no compile-ID lookup, no attach                                                            | No. `Tag` is transient; default switch drops reference. Attributes inaccessible through completed model.     |
| `make_unloaded`                               | No switch case                                                   | No                                                                                                               | No. Same as above.                                                                                           |
| `uncommon_trap` (top-level runtime record)    | No switch case                                                   | No, despite potential `compile_id` and runtime `jvms` children                                                   | No. Its XML content is not stored by this parser route.                                                      |
| `deoptimized`                                 | No switch case                                                   | No, despite possible compile identity                                                                            | No.                                                                                                          |
| `nmethod`                                     | Yes: `handleTagNMethod`                                          | Resolves method from tag method signature; `setTagNMethod` searches that member’s Compilation list by compile ID | Yes: raw Tag stored on matching Compilation; selected fields extracted (`Compilation`).                      |
| `task_queued`                                 | Yes                                                              | Resolves method; creates and stores a new Compilation, attaching queued Tag and compile ID                       | Yes: stored in that Compilation; also emits a `JITEvent(QUEUE)`.                                             |
| `task`                                        | Yes                                                              | Resolves method from task signature, then finds that member’s Compilation by compile ID                          | Yes: stores the `Task` tree on Compilation.                                                                  |
| `sweeper`                                     | Yes                                                              | No method/compilation resolution                                                                                 | Yes: converted to a global `CodeCacheEvent` projection. Original Tag is not stored there.                    |
| `code_cache_full`                             | Yes                                                              | No method/compilation resolution                                                                                 | Yes: converted to global `CodeCacheEvent` projection; original Tag/attributes are not retained as a raw Tag. |
| `task_done` (normally nested inside `<task>`) | Not top-level dispatch; handled while parsing the enclosing task | Parent task supplies compile ID; associated to method/Compilation                                                | Yes: `Tag` stored on Compilation.                                                                            |
| `hotspot_log_done`                            | Yes if present                                                   | No Compilation relation                                                                                          | Stored as the single `JITDataModel.endOfLog` Tag, accessible through `getEndOfLogTag()`.                     |

Evidence: HotSpot tag dispatch `HotSpotLogParser.java:361-411`; compile-specific association
`AbstractLogParser.java:426-515,535-610,626-710`; code-cache conversion `:481-515`; end tag storage `:397-399` and
`JITDataModel.java:448-455`.

Important distinction: a top-level tag and a nested child can have the same `Tag` class and `getAttributes()` API. The
difference is retention path. A nested uncommon trap stays reachable when its task is stored; a top-level uncommon trap
is not recognized/stored in this HotSpot parser. A recognized top-level code-cache tag survives only as a reduced
`CodeCacheEvent`, not as its full original tag.

## 3. Compilation association: example records

Given:

```xml
<task_queued compile_id='342' method='example.Foo bar ()V' stamp='1.0'/>
<task compile_id='342' method='example.Foo bar ()V'>
  ...
</task>
<nmethod compile_id='342' compiler='c2' stamp='1.2' .../>
<make_not_entrant compile_id='342' compiler='c2' zombie='1' stamp='1.3'/>
```

JITWatch processes the first three as follows:

- `task_queued`: resolves `method`, constructs Compilation, stores the queued tag; method receives Compilation
  (`AbstractLogParser.java:544-551`). Adds a global `JITEvent` with stamp/type/member (`:626-643`).
- `task`: resolves its method and uses `member.getCompilationByCompileID(...)`; if found, stores the whole Task on that
  Compilation (`:587-610,661-666`).
- `nmethod`: resolves method, then `setTagNMethod` searches that resolved member’s compilation list by `compile_id` and
  stores the raw tag on a match (`:553-585`). Adds an NMETHOD JITEvent (`:645-659`).
- `make_not_entrant`: falls through default and is not saved. JITWatch does **not** globally search all
  methods/compilations by the tag’s `compile_id` and does not attach it to Compilation. Sharing the value is not enough;
  there is no handler invoking the lookup.

`getCompilationByCompileID(String)` is a search only within one `IMetaMember`’s own compilation list
(`AbstractMetaMember.java:310-324`). It is not a global `JITDataModel` index. Also, nmethod/task handlers first resolve
a method from their own record; the lifecycle tag has no method field in the common format, and no method resolution
occurs for it.

No general API returns “all XML records sharing this compile ID.” A `Compilation` exposes only the tags it was
explicitly given: queued, task, task_done, nmethod. No lifecycle-record slot/list exists in JITWatch 1.7 `Compilation`
(`Compilation.java:51-64,102-141,144-232`).

## 4. Existing JITWatch API access map

### `IReadOnlyJITDataModel` / `JITDataModel`

`IReadOnlyJITDataModel` methods include:

- `getPackageManager(): PackageManager`
- `getEventListCopy(): List<JITEvent>`
- `getCodeCacheEvents(): List<CodeCacheEvent>`
- `getEndOfLogTag(): Tag`
- `findMetaMember(MemberSignatureParts): IMetaMember`
- `getBaseTimestamp(): long`

Source: `core/src/main/java/com/chrisnewland/jitwatch/model/IReadOnlyJITDataModel.java:10-36`.

`JITDataModel.addEvent` stores global JIT events and `getEventListCopy()` returns a copy (`JITDataModel.java:149-164`).
Code-cache events are stored/retrieved as a list (`:440-464`). This is the global model API; it does not expose
arbitrary top-level Tags.

### `IMetaMember` / `AbstractMetaMember`

- `getCompilations(): List<Compilation>` (`IMetaMember.java:56`; implementation `AbstractMetaMember.java:442-446`).
- `getCompilationByCompileID(String): Compilation` (`IMetaMember.java:46`; implementation
  `AbstractMetaMember.java:310-324`), local to this method.
- `getLastCompilation()`, `getCompilation(int)` also available in interface (`IMetaMember.java:57-58`).
- `getQueuedAttributes()` and `getCompiledAttributes()` are convenience projections for queued/latest compiled
  attributes; use the Compilation API to avoid ambiguity among attempts (`IMetaMember.java:38-44`;
  `AbstractMetaMember.java:298-307`).

Method lookup from a log signature can use `MemberSignatureParts.fromLogCompilationSignature(String)` and model
`findMetaMember`; parser itself uses `ParseUtil.findMemberWithSignature` (`MemberSignatureParts.java:149+`;
`IReadOnlyJITDataModel.java:30`; `AbstractLogParser.java:243-281`).

### `Compilation`

Relevant public getters in `core/src/main/java/com/chrisnewland/jitwatch/model/Compilation.java`:

- `getMember(): IMetaMember` (`:72-75`)
- `getCompileID(): String` (`:77-80`)
- `getTagTaskQueued(): Tag` (`:209-212`)
- `getTagNMethod(): Tag` (`:214-217`)
- `getTagTask(): Task` (`:219-222`)
- `getTagTaskDone(): Tag` (`:224-227`)
- `getQueuedAttributes(): Map<String,String>` / `getQueuedAttribute(String)` (`:102-121`)
- `getCompiledAttributes(): Map<String,String>` / `getCompiledAttribute(String)` (`:123-142`)
- addresses/assembly and parsed flags/levels/timestamps elsewhere in the class.

Raw tags are retained for these four record slots. There is no getter for `make_not_entrant`, `make_unloaded`, top-level
runtime `uncommon_trap`, or `deoptimized` because these tags are never attached.

### `Tag` / `Task`

- `getName(): String`, `getAttributes(): Map<String,String>`, `getChildren(): List<Tag>`, `getParent(): Tag`
  (`Tag.java:65-68,132-150`).
- `getNamedChildren(String): List<Tag>` and `getFirstNamedChild(String)` (`Tag.java:83-109`).
- `Task` extends `Tag` and indexes task dictionaries for method/type/klass and bytecode maps. It does not change
  top-level lifecycle tag retention (`Task.java`).

### `CodeCacheEvent`

`IReadOnlyJITDataModel.getCodeCacheEvents()` returns list. `CodeCacheEvent` fields/getters include type, stamp, native
code size, free cache, native address, optional `Compilation`, and compilation level (`CodeCacheEvent.java:8-80`). The
Compilation reference is set for compilation-type code-cache samples in `AbstractLogParser.handleTagTask()`; aggregate
SWEEPER/CACHE_FULL events are not method-specific. The raw XML tag and arbitrary attributes are not retained in
`CodeCacheEvent`.

### `JITEvent`

`getEventListCopy()` returns global events. `JITEvent` has `getStamp(): long`, `getEventType(): EventType`,
`getEventMember(): IMetaMember` (`JITEvent.java:13-38`). It does **not** contain compile ID, Compilation reference,
original Tag, or arbitrary attributes. Parser creates it for QUEUE and NMETHOD events in
`AbstractLogParser.java:626-659`; not for lifecycle tags in question.

## 5. Practical Java examples

Examples below use public JITWatch APIs and assume parsing is complete and `IReadOnlyJITDataModel model` is already
available. They are source-matched snippets; surrounding service wiring/serialization is intentionally omitted.

### 5.1 Find one method and get all compilations

```java
import com.chrisnewland.jitwatch.model.*;

MemberSignatureParts parts = MemberSignatureParts
    .fromLogCompilationSignature("example.Foo bar ()V");
IMetaMember member = model.findMetaMember(parts);

if (member != null) {
    for (Compilation c : member.getCompilations()) {
        System.out.println(c.getCompileID() + " " + c.getLevel());
    }
}
```

`fromLogCompilationSignature` may throw `LogParseException`; handle it in the service. Method resolution depends on
JITWatch having built that member in its model.

### 5.2 Read raw attributes from a compilation’s nmethod Tag

```java
Tag nmethod = compilation.getTagNMethod();
if (nmethod != null) {
    Map<String, String> attrs = nmethod.getAttributes();
    String compileId = attrs.get("compile_id");
    String address = attrs.get("address");
    String stamp = attrs.get("stamp");
}
```

This works because nmethod Tag was explicitly retained on the Compilation.

### 5.3 Walk nested task records

```java
static void visit(Tag tag) {
    if ("uncommon_trap".equals(tag.getName())) {
        Map<String, String> attrs = tag.getAttributes();
        // Inspect bci/reason/action/comment and any additional raw attributes.
    }
    for (Tag child : tag.getChildren()) {
        visit(child);
    }
}

Task task = compilation.getTagTask();
if (task != null) visit(task);
```

This visits descendants of the retained task, not unrelated top-level tags.

### 5.4 Retrieve all global code-cache events

```java
for (CodeCacheEvent event : model.getCodeCacheEvents()) {
    System.out.println(event.getEventType() + " " + event.getStamp()
        + " free=" + event.getFreeCodeCache());
    Compilation c = event.getCompilation(); // may be null for aggregate events
}
```

### 5.5 Retrieve all JIT timeline events

```java
for (JITEvent event : model.getEventListCopy()) {
    IMetaMember m = event.getEventMember();
    System.out.println(event.getStamp() + " " + event.getEventType()
        + " " + (m == null ? "" : m.toString()));
}
```

These event objects do not expose compile IDs or raw tags. If IDs are needed, inspect the associated member’s
compilation list and use known compilation event data cautiously; `JITEvent` itself is not the join record.

### 5.6 Can existing API retrieve top-level lifecycle records?

```java
// No existing API equivalent exists in JITWatch 1.7:
// model.getMakeNotEntrantEvents(); // DOES NOT EXIST
// compilation.getTagMakeNotEntrant(); // DOES NOT EXIST
```

This is not a compile-ready call; it demonstrates absence, not a proposed API. For the already-parsed model, there is no
retained Tag to search. `model.getEndOfLogTag()` only returns the designated end tag, not all unknown top-level tags.
`getEventListCopy()` and `getCodeCacheEvents()` contain projections created by handlers, not arbitrary tags.

## 6. Current JIT-Observe integration findings

The current JIT-Observe repository/source is **not present in this workspace**. Earlier workspace searches found
JITWatch, OpenJDK checkouts, documents, and a standalone extractor, but no JIT-Observe backend. Therefore I cannot
truthfully identify current service classes, existing API DTOs/endpoints, or fields already serialized to the frontend.

What can be stated from JITWatch’s public model:

- If the service has a `Compilation`, its queued/task/task_done/nmethod raw Tag data and attributes are available
  through the getters above.
- Nested task descendants are available by traversing `Compilation.getTagTask()`.
- Global `JITEvent` and `CodeCacheEvent` projections are available through `IReadOnlyJITDataModel`.
- `make_not_entrant`, `make_unloaded`, top-level runtime `uncommon_trap`, and `deoptimized` records are not available
  after JITWatch parsing in this version: no handler attaches or globally stores them.
- For `sweeper` and `code_cache_full`, projected summary fields are accessible; original arbitrary attributes are not
  preserved by `CodeCacheEvent`.

To inspect the actual JIT-Observe API mapping, its source repository (or relevant backend files) must be added to the
workspace. No integration behavior is inferred here.

## 7. Accessible / inaccessible / discarded summary

| Information                                       | Existing JITWatch API after parse? | Why                                                                                 |
|---------------------------------------------------|------------------------------------|-------------------------------------------------------------------------------------|
| Compilation method list and IDs                   | Yes                                | `IMetaMember.getCompilations()`, `Compilation.getCompileID()`                       |
| Raw queued/nmethod attributes                     | Yes                                | retained `Tag` getters and `getAttributes()`                                        |
| Raw nested task attributes/children               | Yes                                | retained `Task` tree                                                                |
| task_done attributes                              | Yes                                | retained Tag getter                                                                 |
| Global queue/nmethod event list                   | Yes, reduced form                  | `getEventListCopy()` → `JITEvent` has timestamp/type/member, not compile ID/raw tag |
| Global code-cache events                          | Yes, reduced form                  | `getCodeCacheEvents()` → `CodeCacheEvent`; raw tag attrs not retained               |
| Top-level `make_not_entrant` / `make_unloaded`    | No                                 | dispatch default does not retain; no model slot/list                                |
| Top-level runtime `uncommon_trap` / `deoptimized` | No                                 | no dispatch case/store path in inspected parser                                     |
| Unknown top-level tag attributes                  | No after parse                     | Tag is transient; no raw-record collection                                          |

## 8. Exact source references

- Tag construction, top-level vs child:
  `core/src/main/java/com/chrisnewland/jitwatch/core/TagProcessor.java:176-200,215-237`.
- Task-local dictionaries: `TagProcessor.java:239-279` and subsequent cases.
- Tag generic storage and APIs:
  `core/src/main/java/com/chrisnewland/jitwatch/model/Tag.java:23-40,59-68,83-109,132-150`.
- Body line parsing/dispatch:
  `core/src/main/java/com/chrisnewland/jitwatch/parser/hotspot/HotSpotLogParser.java:154-174`; top-level switch
  `:361-411`.
- Queue/nmethod/task handlers:
  `core/src/main/java/com/chrisnewland/jitwatch/parser/AbstractLogParser.java:426-515,535-610,626-672,674-710`.
- Compilation retained tag slots/getters:
  `core/src/main/java/com/chrisnewland/jitwatch/model/Compilation.java:51-64,102-142,144-232`.
- Method compilation API: `core/src/main/java/com/chrisnewland/jitwatch/model/IMetaMember.java:38-58`;
  `AbstractMetaMember.java:310-324,442-446`.
- Data model public interface: `core/src/main/java/com/chrisnewland/jitwatch/model/IReadOnlyJITDataModel.java:10-36`.
- Global event storage/access:
  `core/src/main/java/com/chrisnewland/jitwatch/model/JITDataModel.java:149-164,440-464,448-455`.
- Event field surface: `core/src/main/java/com/chrisnewland/jitwatch/model/JITEvent.java:13-38`;
  `core/src/main/java/com/chrisnewland/jitwatch/model/CodeCacheEvent.java:8-80`.
- Method signature parsing: `core/src/main/java/com/chrisnewland/jitwatch/model/MemberSignatureParts.java:131-177`.
