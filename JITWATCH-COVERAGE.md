# Audit: was everything JITWatch parsed actually shown in `Main`?

Date: 2026-09-29 - Library: `jitwatch-ui-1.7.0-shaded-win-x64.jar` - Log: `hotspot.log` (20784 lines, HotSpot
`-XX:+LogCompilation`)

## Short answer

**No.** The previous `Main` + `JitReportBuilder` covered roughly **6 of ~40 tag types**
and **none of the model- or parser-level data**. Worse, two of those six were broken
outright - see "Bugs" below.

---

## 1. Critical bugs (data was silently dropped)

| # | What                                                                                                                                                                                                                  | Consequence                                                                                                                                                                                                                                 |
|---|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1 | `JitReportBuilder.collectParseInformation()` registered an `ICompilationVisitable` whose `visitTag()` body was **empty**. `walkParseTree()` was **dead code** - nothing ever called it.                               | `Inlining decisions:` and `Virtual call sites:` always printed `0`. That is 478 `inline_fail` + 476 `inline_success` + 962 `call` tags that simply vanished.                                                                                |
| 2 | `parseInt()` used `Integer.parseInt`. HotSpot log attributes are decimal: `stamp='0.072'`, `cnt='18772.000000'`, `prob='0.987908'`.                                                                                   | Every non-integral attribute became `0`.                                                                                                                                                                                                    |
| 3 | For `inline_success` / `inline_fail` the code read `methodId` from the preceding `TAG_CALL`/`TAG_METHOD`, but **never read the `method` attribute of the inline tags themselves** - and the log does not contain one. | Even with the walk enabled, the callee would have been "the last method seen", i.e. wrong.                                                                                                                                                  |
| 4 | `Compilation.getQueuedAttributes()` / `getCompiledAttributes()` were never read.                                                                                                                                      | Loss of `bytes`, `count`, `iicount`, `backedge_count`, `hot_count`, `osr_bci`, `compile_kind`, `nmsize`, `entry`, `address`, `relocation_offset`, `insts_offset`, `scopes_data_offset`, `metadata_offset`, `nul_chk_table_offset` and more. |
| 5 | `IJITListener.handleLogEntry()/handleErrorEntry()/handleReadStart()/handleReadComplete()` were empty.                                                                                                                 | Loss of the parser's own messages (`Header lines : N`, `Assembly lines : N`, warnings).                                                                                                                                                     |
| 6 | `CompilationInfo.assembly` was populated but **never printed**.                                                                                                                                                       | Loss of the entire disassembly (`AssemblyMethod` -> blocks -> instructions with safepoints, annotations, `{optimized virtual_call}`).                                                                                                       |

---

## 2. Tag types that were not handled at all

JITWatch understands these tag types (`JITWatchConstants`), but the old code had no
record for any of them:

| Tag                                | What it carries                                                                                |
|------------------------------------|------------------------------------------------------------------------------------------------|
| `bc`                               | bytecode index and opcode (the anchor for all bci context)                                     |
| `call` (non-virtual)               | monomorphic calls, counters, `prof_factor`                                                     |
| `direct_call`, `virtual_call`      | C1 call-kind markers                                                                           |
| `predicted_call`                   | profile-predicted classes for resolved virtual calls                                           |
| `intrinsic`                        | intrinsics (`_hashCode`, `_minD`, ...) plus `nodes`                                            |
| `branch`                           | branch profiles: `taken` / `not_taken` / `cnt` / `prob`                                        |
| `dependency`                       | compilation dependencies (`unique_concrete_method`, ...)                                       |
| `cast_up`                          | array / type narrowing                                                                         |
| `eliminate_allocation`             | removed allocations (`scalar_replaced`, `scalar_replaced_with_array`, `eliminated_allocation`) |
| `eliminate_lock`                   | eliminated synchronization                                                                     |
| `assert_null`                      | inserted null checks                                                                           |
| `hot_throw`                        | hot throws (deopt instead of inlining)                                                         |
| `inline_level_discount`            | inline level discounts                                                                         |
| `observe`                          | optimizer observations (`has_exception_handlers`)                                              |
| `jvms`                             | nested JVM starts (lambda / MethodHandle), including their own `<task>`                        |
| `late_inline`                      | late inlining plus a nested `<task>`                                                           |
| `type` / `klass` / `method`        | the parse dictionary - without it no `id` can be resolved                                      |
| `regalloc`                         | register allocation attempts                                                                   |
| `code_cache`                       | code cache snapshots taken during compilation                                                  |
| `start_compile_thread`             | compiler thread startup                                                                        |
| `phase` / `phase_done`             | legacy C1 phases                                                                               |
| `make_not_entrant` / `deoptimized` | runtime events outside `<parse>`                                                               |
| `failure` (as its own type)        | compilation failure reasons                                                                    |
| `comment`                          | optimizer comments                                                                             |

---

## 3. Data that did not exist in the report model at all

**Parser level (`ILogParser`)**

- `getSplitLog()` -> `headerLines`, `classLoaderLines`, `compilationLines`, `assemblyLines`
- `getParsedClasspath().getClassLocations()` -> where bytecode will be loaded from
- `getVMCommand()`, `hasParseError()`, `isHiddenClassWarningNeeded()` / `getHiddenClassWarningMessage()`
- `ILogParseErrorListener` callbacks and `IJITListener` messages

**Model level (`JITDataModel`)**

- `getJITStats()` - every counter: classes, methods, constructors, C1/C2/C2N, OSR,
  modifiers (public/private/static/final/...), `getTotalCompileTime()`, `getNativeBytes()`
- `getEventListCopy()` - the JIT event timeline (QUEUE / NMETHOD_C1 / C2 / C2N / TASK)
- `getCodeCacheEvents()` - COMPILATION / SWEEPER / CACHE_FULL with size and address
- `getCompilerThreads()` - threads, their compilations, largest nmethod/bytecode, timestamps
- `getEndOfLogTag()` - the `<hotspot_log>` root: `vm_version`, `vm_arguments`, `tty`, `command`
- `getBaseTimestamp()`, `getJDKMajorVersion()`

**Package / class level**

- `MetaPackage.hasCompiledClasses()`, the child package tree
- `MetaClass`: `isInterface()`, `isMissingDef()`, `hasCompiledMethods()`, `getTreePath()`

**Member level**

- modifiers, return type, parameter types, `isConstructor()`
- `getInstructions()` - the bytecode
- `getSourceMethodSignatureRegEx()`
- `getQueuedAttributes()` / `getCompiledAttributes()`

**Compilation level**

- `getIndex()`, `getSignature()`, `toStringVerbose()`
- `isC2N()`, `getOSRBCI()`, `getNativeAddress()`, `getEntryAddress()`
- the three timestamps separately: `getStampTaskQueued()`, `getStampTaskCompilationStart()`, `getStampNMethodEmitted()`
- `getCompilerThread()`
- the entire disassembly

---

## 4. What was done about it

### Structure

```
src/main/java/com/observe/
  Main.java             CLI, parsing, report order
  JitReportBuilder.java extracts the data out of the JITWatch model
  JitReport.java        report model (lossless)
  JitReportPrinter.java formatting
```

### The "lose nothing" strategy

1. **RawTag** - a snapshot of the entire `<task>` XML tree (tag, all attributes, text,
   children). This guarantees that even a tag we did not anticipate is visible via `--raw`.
2. **Typed records** - every known tag becomes a record that **keeps a full copy of the
   source attributes** in `Record.attrs`.
3. **Fall back to the raw id** - when an `id` cannot be resolved, the raw id is shown
   instead of nothing.
4. **Section 7, "Tag coverage"** - a list of every tag type encountered while walking,
   flagged `yes` / `raw-only`. That list is the actual "did anything get lost" metric.

### Key detail of the tree walk

In a HotSpot log, `inline_success` / `inline_fail` carry **no** `method` attribute. The
callee is taken from the **most recent `<call method='..'>`** in document order, and the
bci from the most recent `<bc bci='..'>`. A nested `<parse>` opens a new scope (the
callee of that level is the method being parsed), so the walk state is carried through
the recursion rather than re-derived.

### Report sections

| Section | Contents                                                                  |
|---------|---------------------------------------------------------------------------|
| 1       | Log, parse errors, parser messages, `SplitLog`, classpath, hsdis          |
| 2       | VM, `JITStats`, `<hotspot_log>` root tag, code cache events               |
| 3       | JIT event timeline (histogram + full list with `--events`)                |
| 4       | Compiler threads                                                          |
| 5       | Package and class tree                                                    |
| 6       | **Members**: summary table plus a detailed breakdown of every compilation |
| 7       | Tag coverage                                                              |

### CLI

```
java -cp "target/classes;lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" com.observe.Main [options] [file]

--log <file>       log file (defaults to hotspot.log)
--filter <package> keep only members of this package
--limit N          members to expand in detail (0 = all, default 50)
--event-limit N    JIT events to print under --events (0 = all, default 200)
--events           full list of JIT events
--raw              full <task> XML trees, raw record attributes, bytecode
--raw-depth N      limit how deep --raw expands
--assembly         disassembled machine code
--no-bytecode      do not print bytecode
--no-splitlog      do not print the header lines
```

### Verification

The code could not be compiled in the development sandbox (no JDK available, and Maven
Central / Adoptium / Docker Hub are unreachable), so every JITWatch method call used in
the new code was checked against the real signatures extracted from the library's
`.class` files, and every `TAG_*` / `ATTR_*` constant was checked against the
`JITWatchConstants` constant pool and against the real `hotspot.log`.

Result: 35 tag types handled; every tag type present in `hotspot.log` has a typed record (100% coverage).
