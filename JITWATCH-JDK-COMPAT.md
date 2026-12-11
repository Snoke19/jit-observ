# JITWatch behaviour across JDK versions

JIT Observatory persists what JITWatch 1.7.0 extracts from a HotSpot `-XX:+LogCompilation` log. Several parts of that
extraction are version-branched inside JITWatch (`HotSpotLogParser` checks `JITDataModel.getJDKMajorVersion()`), so the
same application running on different JDKs produces different reports, different warnings, and different line counts.

This page lists the flags a log needs, how to run against different JDKs, what differs between them, what it means for
a persisted report, and how to get a clean parse.

## Run flags

### Minimum set

```
-XX:+UnlockDiagnosticVMOptions
-XX:+LogCompilation
-XX:+PrintAssembly
-XX:LogFile=hotspot.log
```

Your current four flags are exactly this set — nothing is missing from them. Without `-XX:LogFile` the log goes to
stdout; without `-XX:+UnlockDiagnosticVMOptions` the VM refuses to start:

```
Error: VM option 'PrintAssembly' is diagnostic and must be enabled via -XX:+UnlockDiagnosticVMOptions.
Error: The unlock option must precede 'PrintAssembly'.
```

And without a working hsdis next to `jvm.dll` `PrintAssembly` produces no instruction text.

Order matters: `-XX:+UnlockDiagnosticVMOptions` must come **before** `-XX:+LogCompilation` and `-XX:+PrintAssembly`,
not after them.

| Flag                                                 | Required | What it adds                                                                                     |
|------------------------------------------------------|----------|--------------------------------------------------------------------------------------------------|
| `-XX:+UnlockDiagnosticVMOptions`                     | yes      | gates the two diagnostic flags below                                                             |
| `-XX:+LogCompilation`                                | yes      | the `<uncommon_trap>`, `<task>`, `<nmethod>`, `<klass>` events JITWatch parses                   |
| `-XX:+PrintAssembly`                                 | yes      | disassembly inside each compiled method (needs hsdis, see [HSDIS-BUILD.md](HSDIS-BUILD.md))      |
| `-XX:LogFile=hotspot.log`                            | no       | writes the log to a file instead of stdout; relative paths resolve against the working directory |
| `-XX:+PrintInlining`                                 | no       | `<inline_*>` events, i.e. the inlining tree; verified on 27.0.1.0.3                              |
| `-XX:+DebugNonSafepoints`                            | no       | more accurate source/line attribution for inlined frames                                         |
| `-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles` | no       | dumps lambda proxies so JITWatch can resolve them (≥ 21, see below)                              |

Two practical notes:

- Point `-XX:LogFile` at a fresh name per run. A single `hotspot.log` gets rewritten, and mixing a JDK 17 log with a JDK
  27 log is the usual reason a report looks inconsistent.
- In IntelliJ the working directory is the run configuration's one (project root by default), so `hotspot.log` lands
  there, not next to the class file.

### Flags that no longer exist

`-XX:+TraceClassLoading` appears in many older JITWatch recipes. It is an expired flag since JDK 17: the VM prints
`Unrecognized VM option 'TraceClassLoading'` and refuses to start (verified on 27.0.1.0.3). Do not add it.

It was not decorative: JITWatch builds class locations from the `[Loaded <class> from <url>]` lines that flag
produced. On a modern JDK the log has none, so class resolution depends on the configured class locations of the
upload (`projectDirectory`: `target/classes`, plus `DUMP_LAMBDA_PROXY_CLASS_FILES` / `DUMP_CLASS_FILES` when they
exist). The header's `java.class.path` is used only as a fallback for the report's logged class locations when
JITWatch parsed no classpath. The report's "Class loader" bucket stays `0` for the same reason, which is expected.

## Running with different JDKs

### 1. Choose the JDK

- IntelliJ: *Project Structure → Project → SDK*, or the *JRE* field of the run configuration. Both must point at the
  same JDK, otherwise the log header and the classes come from different runtimes.
- Command line: call the interpreter explicitly, so `PATH` cannot pick another one:

  ```
  <JDK_HOME>\bin\java.exe -version
  ```

- Confirm from the log itself, not from the local setup: header lines `java.vm.version`, `java.home` and
  `sun.boot.library.path` say which JDK actually ran.

### 2. Put hsdis where that JDK looks for it

The DLL is the same file for every JDK on the machine; only the directory differs:

| JDK  | Directory next to `jvm.dll` |
|------|-----------------------------|
| ≤ 23 | `<JDK_HOME>\lib\server\`    |
| ≥ 24 | `<JDK_HOME>\bin\server\`    |

JDK 8 additionally has the `jre` sub-home: `<JDK_HOME>\jre\bin\server\`. Keeping one copy in each installed JDK is
cheapest — no per-run configuration is involved, the VM discovers it by name.

### 3. Run

Everything is identical across JDKs except the lambda-proxy flag. Pick the matching row from the table in
[Flag and message depend on the JDK](#flag-and-message-depend-on-the-jdk).

```powershell
& "<JDK_HOME>\bin\java.exe" -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -XX:+PrintAssembly -XX:LogFile=hotspot.log -cp target\classes com.observe.demo.Test
```

On this machine, for example:

```powershell
& "C:\Users\Alex\.jdks\openjdk-27.0.1.0.3\bin\java.exe" -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -XX:+PrintAssembly -XX:LogFile=hotspot.log -cp "target\classes;DUMP_LAMBDA_PROXY_CLASS_FILES" com.observe.demo.Test
```

For JDK 21+, add `-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles` and include the dump directory on `-cp` so the log
header lists it (only then do the dumped `$…Lambda.class` files land somewhere JITWatch searches).

### 4. Check the log before uploading it

- `0x…:\tmov` lines present → hsdis loaded. If instead the log says `Loading hsdis library failed, undisassembled code
  is shown in MachCode section`, the DLL is in the wrong directory or is a pre-JDK-9 build.
- Section header `[Disassembly]` (JDK > 11) or `[MachCode]` (≤ 11) tells you which parser branch JITWatch will take.
- `java.vm.version` in the header is the JDK the report will claim. JITWatch derives its warning text and flag hints
  from that number, so a log from another JDK gives different advice for the same application.

### Per-JDK summary

| JDK   | Lambda dump flag                                     | hsdis dir        | Assembly header | Expected parser noise                                 |
|-------|------------------------------------------------------|------------------|-----------------|-------------------------------------------------------|
| 8     | `-Djdk.internal.lambda.dumpProxyClasses=<dir>`       | `jre\bin\server` | `[MachCode]`    | none of the below                                     |
| 11    | `-Djdk.internal.lambda.dumpProxyClasses=<dir>`       | `lib\server`     | `[MachCode]`    | none of the below                                     |
| 15–20 | `-Djdk.internal.lambda.dumpProxyClasses=<dir>`       | `lib\server`     | `[Disassembly]` | hidden-class warning, no flag for `defineHiddenClass` |
| 21–23 | `-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles` | `lib\server`     | `[Disassembly]` | continuation `compile_kind="cnt"`                     |
| 24+   | `-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles` | `bin\server`     | `[Disassembly]` | continuation `compile_kind="cnt"`                     |

## Hidden / lambda class warning

### What triggers it

JITWatch resolves every hidden or lambda class found in the log to a class file, by looking for that file inside its
class locations. Those locations come from two places only:

- `[Loaded <class> from <url>]` lines in the log (class-loader lines), and
- the configured class locations of JITWatch itself.

The log header's `java.class.path` is *not* read by JITWatch. Class locations are derived per upload from the
request's `projectDirectory` (`target/classes`, plus `DUMP_LAMBDA_PROXY_CLASS_FILES` / `DUMP_CLASS_FILES` when they
exist), and `ParserConfigurer` resolves them; source locations come from `src/main/java` and the JDK's `src.zip`.
Because `-XX:+TraceClassLoading` is gone, modern logs contribute no class-loader lines of their own.

If none of those locations contains the hidden class file, the parser sets
`sawUnresolvableLambdaClass` / `sawUnresolvableDefineHiddenClass` and builds the warning that
`SessionAnalysis.computeWarning` turns into the session status warning plus
`ERR: Hidden/dynamic class files could not be located; see parse log for details.`

Nothing is dropped from the report. What is lost is bytecode/source for the affected methods. The file must still exist
on the machine that *parses* the log — uploading a log from a machine where the proxy classes are gone won't clear it.

### Flag and message depend on the JDK

| JDK   | Dump flag advertised by JITWatch                               | Output location                                           |
|-------|----------------------------------------------------------------|-----------------------------------------------------------|
| ≥ 21  | `-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles` (boolean) | `DUMP_LAMBDA_PROXY_CLASS_FILES/` in the working directory |
| 15–20 | `-Djdk.internal.lambda.dumpProxyClasses=/your/dump/dir` (path) | the given directory                                       |
| ≤ 14  | `-Djdk.internal.lambda.dumpProxyClasses=/your/dump/dir` (path) | the given directory                                       |

The wording differs too: on ≥ 21 the message is the "Lambda proxy classes (JDK n, hidden-class backed)" variant, on
15–20 the same property is still named but the text drops the flag-hint difference, and on ≤ 14 lambdas are ordinary
`Foo$$Lambda$1` classes.

The `Lookup.defineHiddenClass` section of the warning follows the same split: `-Djdk.invoke.MethodHandle.dumpClassFiles`
is offered on ≥ 21 only; on 15–20 JITWatch prints "No standard JVM flag is available on this JDK version". So on older
JDKs part of the warning is not actionable through configuration at all.

JDK-internal hidden classes are excluded by JITWatch (`isJvmInternalHiddenClass`), so they never cause the warning.

### How to clear it (JDK 21+)

1. Add to the VM options of the run that writes the log:

   ```
   -Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles
   ```

2. Make the dump directory available to the parsing server, either by setting `classLocations` to the dump directory
   or by setting `artifactsDirectory` so that it contains `DUMP_LAMBDA_PROXY_CLASS_FILES`:

   ```
   classLocations=target/classes,DUMP_LAMBDA_PROXY_CLASS_FILES
   ```

   JITWatch needs the *directory that contains* the package tree, not `p\` or a package subdirectory. Classes that a
   flag cannot dump (`Lookup.defineHiddenClass`) still produce the warning.

3. Keep the dump directory on disk where the parsing machine can reach it, then regenerate the log. The flag has to be
   present in the run that produced `hotspot.log`; an existing log cannot be repaired by re-parsing it.

   Note: classes a flag cannot dump (`Lookup.defineHiddenClass`) still produce the warning, so it will not drop to
   zero for every program.

The warning is produced at parse time from the configured class locations. If the configured path contains the dumped
proxies, JITWatch can resolve them; if it does not, the report records the hidden-class warning.

### Dump layout

The VM writes the proxies mirroring their package structure, with the hidden-class suffix preserved — which is exactly
the name that appears in the log:

```
DUMP_LAMBDA_PROXY_CLASS_FILES\com\observe\demo\Test$$Lambda.0x0000000011040400.class
```

## Assembly section format

| JDK  | Section header  | Parser used                                   |
|------|-----------------|-----------------------------------------------|
| > 11 | `[Disassembly]` | `AssemblyProcessor`                           |
| ≤ 11 | `[MachCode]`    | per-architecture parser (`AssemblyParserX86`) |

Consequence for reports: `assemblyLines` counts and the "assembly available" signal come from different code paths, and
old logs look different even when both were generated with a working hsdis.

## Continuation nmethods

From JDK 19/21 on (Loom) the log contains continuation entry points such as
`jdk.internal.vm.Continuation::enterSpecial` with `compile_kind="cnt"` and no `compiler` attribute. JITWatch 1.7.0
expects that attribute on every `<nmethod>` and records:

```
ERR: Missing Compiler attribute <nmethod ... compile_kind="cnt" .../>
```

Two lines per run, harmless, not fixable from the run configuration. A JDK 17 log does not contain them.

## hsdis

- The DLL is tied to the CPU architecture (`amd64`) and to the JDK 9+ plugin ABI (`decode_instructions_virtual`), not to
  a JDK version. One build serves every installed JDK.
- JDK 8-era builds export only `decode_instructions` and fail on every modern JDK.
- Install path changed in JDK 24: `<JDK_HOME>\bin\server\` (next to `jvm.dll`) instead of `<JDK_HOME>\lib\server\`.
- Build instructions: [HSDIS-BUILD.md](HSDIS-BUILD.md).

## Report fields affected by the JDK

`ParserInfo` stores what JITWatch reported, so reports from different JDKs legitimately differ in:

- `jdkMajorVersion` and `baseTimestamp`;
- `hiddenClassWarning` / `hiddenClassWarningNeeded` — message text is version-specific;
- `classLoaderLines` — a run that touches only CDS-archived classes logs no `<class_load>` events, so `0` is normal
  for small programs;
- `logMessages` — new JDKs add nmethod shapes the parser does not model (e.g. `compile_kind="cnt"`).

## Verification status

- Checked on a real run: JDK 27.0.1.0.3 (Oracle build, Windows amd64) — the four flags above, assembly output, the
  lambda dump flag and its `DUMP_LAMBDA_PROXY_CLASS_FILES\…` layout, `-XX:+PrintInlining` events, the
  `TraceClassLoading` startup failure, and the `Missing Compiler attribute` messages.
- The header's `java.class.path` is not passed to JITWatch. To resolve dumped lambda proxies, configure their
  directory through `classLocations` or `artifactsDirectory` (see [How to clear it](#how-to-clear-it-jdk-21)).
- Not checked by running: JDK 15–20 and ≤ 14 behaviour. Those rows come from the branches compiled into
  `com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser` in `lib/jitwatch-ui-1.7.0-shaded-win-x64.jar`, not from
  observed runs. `openjdk-26.0.2.1` and `openjdk-27.0.1.0.2` in `.jdks` are empty stubs, so no second JDK was available
  for a real comparison.
