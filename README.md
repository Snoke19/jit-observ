# JIT Observatory

Parses a **HotSpot `-XX:+LogCompilation` log** using the
[JITWatch 1.7.0](https://github.com/AdoptOpenJDK/jitwatch) library and produces a full
report of everything the library was able to extract from the log.

## Features

1. **Full log breakdown** - from `<vm_version>` down to the disassembled machine code
2. **Nothing gets lost** - raw `<task>` XML trees plus a typed record for every tag
3. **Id resolution** - `method='1104'` is turned into
   `java.util.HashMap hash (java/lang/Object;)int` through the parser dictionary
4. **Layered reporting** - parser, VM, model, events, code cache, threads,
   packages/classes, members, tag coverage
5. **Package filter** - `--filter com.observe`

The detailed audit of what used to be reported, and of what was added, is in
[JITWATCH-COVERAGE.md](JITWATCH-COVERAGE.md).

## Requirements

- JDK 11+ (the pom targets `source/target = 11`)
- `lib/jitwatch-ui-1.7.0-shaded-win-x64.jar`

## Build

```bash
mvn -q package
```

## Run

```bash
java -cp "target/classes;lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" com.observe.Main [options] [file]
```

Producing a log:

```bash
java -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation \
     -XX:+PrintCompilation -XX:+PrintInlining \
     -XX:LogFile=hotspot.log -cp target/classes com.observe.test.Test
```

### Options

| Option               | Description                                                          |
|----------------------|----------------------------------------------------------------------|
| `--log <file>`       | log file (defaults to `hotspot.log`)                                 |
| `--filter <package>` | keep only members whose FQN starts with this package                 |
| `--limit N`          | members to expand in detail (0 = all, default 50)                    |
| `--event-limit N`    | JIT events to print under `--events` (0 = all, default 200)          |
| `--events`           | print the full list of JIT events                                    |
| `--raw`              | complete `<task>` XML trees, raw record attributes, bytecode listing |
| `--raw-depth N`      | limit how deep `--raw` expands                                       |
| `--assembly`         | print the disassembled machine code                                  |
| `--no-bytecode`      | do not print bytecode                                                |
| `--no-splitlog`      | do not print the header lines                                        |

Exit codes: `0` success, `2` bad command line (unknown option, missing option value,
or a log file that does not exist). A non-numeric value for `--limit`, `--event-limit`
or `--raw-depth` is a warning, not an error: the default is used and the run continues.

Examples:

```bash
# full report
java -cp "target/classes;lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" com.observe.Main

# own code only, with raw XML trees
java -cp "target/classes;lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" \
     com.observe.Main --filter com.observe --raw --limit 0
```

## Structure

| Path                              | Role                                                               |
|-----------------------------------|--------------------------------------------------------------------|
| `Main.java`                       | entry point: sequences the work, owns the exit codes               |
| `CommandLine.java`                | option grammar and the single-sourced `--help` text                |
| `ParseCollector.java`             | JITWatch parsing callbacks (log messages, parse errors)            |
| `JitReportBuilder.java`           | extracts the data out of `JITDataModel`                            |
| `JitReportPrinter.java`           | formatting                                                         |
| `model/`                          | report model (lossless): class tree, methods, compilations         |
| `model/tags/`                     | one typed record per HotSpot log tag, all extending `model.Record` |
| `model/asm/`                      | structured snapshot of JITWatch disassembly                        |
| `util/Attrs.java`                 | forgiving readers for the attribute maps on each record            |
| `src/main/java/com/observe/test/` | small driver used to produce a log                                 |

Every model class is its own file. `Record` is the common base of the typed
tag records: it carries `compileId`, `depth`, `stampSeconds` and the raw
`attrs` map, so no attribute of a modelled tag is ever lost. Note that
`java.lang.Record` (Java 14+) shares the simple name - files that use it
carry an explicit `import com.observe.model.Record;`, which wins over the
implicit `java.lang` import.

## What gets reported

| Section | Data                                                                                                |
|---------|-----------------------------------------------------------------------------------------------------|
| 1       | log, parse errors, parser messages, `SplitLog`, classpath, hsdis                                    |
| 2       | VM (`vm_version` / `vm_arguments` / `tty`), `JITStats`, `<hotspot_log>` root tag, code cache events |
| 3       | JIT event timeline (`QUEUE` / `NMETHOD_C1` / `C2` / `C2N` / `TASK`)                                 |
| 4       | compiler threads: their compilations, largest nmethod/bytecode, timestamps                          |
| 5       | package and class tree                                                                              |
| 6       | members: compilations, inlines, calls, branches, traps, dependencies, disassembly                   |
| 7       | tag coverage - the "nothing was lost" metric                                                        |

## Next steps

- export the report to JSON / HTML
- diff two logs (before/after a change)
- attach to a live JVM via `EventStream.openRepository()`
