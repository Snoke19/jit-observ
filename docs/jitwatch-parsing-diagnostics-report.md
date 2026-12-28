# JITWatch Parsing Diagnostics for a Spring HotSpot Log

## Inputs

- Server `console.log`: `C:\Users\Alex\IdeaProjects\jit-observ\console.log`
- HotSpot log: `C:\Users\Alex\IdeaProjects\demo_jitlog_spring\hotspot.log`
    - size: ~87 MB, ~1.3 million lines
    - JVM: Corretto 17 (`17.0.21.1+2-LTS`)
    - `java.home`: `C:\Users\Alex\.jdks\corretto-17.0.21.1`
    - JIT Observatory server also runs on Corretto 17
    - `javap.exe` for bytecode lookup is taken from the same Corretto 17

The JDK configuration is correct: classpath and `java.home` from the log properties were recognized, and there is no
`UnsupportedClassVersionError`. Most messages in `console.log` are JITWatch 1.7 behavior while analyzing a Spring
project, not an environment configuration failure.

## What the Logs Show

### 1. `ClassNotFoundException: 'jdk.proxy2.$ProxyNN'` — Expected for Spring

Example:

```text
ERR com.chrisnewland.jitwatch.util.ParseUtil ClassNotFoundException: 'jdk.proxy2.$Proxy25'
ERR com.chrisnewland.jitwatch.util.ParseUtil ClassNotFoundException: 'jdk.proxy2.$Proxy26'
```

Cause: Spring AOP/annotations create JDK proxy classes (`jdk.proxy2.$Proxy*`) at runtime through `ProxyGenerator`. They
do not exist in `target/classes` or in any jar, so JITWatch cannot load them from the classpath.

- This is not a JIT data parsing failure: compilation events for those methods are present in the log.
- Bytecode metrics cannot be obtained from the classpath for these methods because the class files are not there.
- On the JITWatch side this can only be fixed as noise reduction: log runtime-generated proxies at DEBUG instead of
  ERROR.
- Optional experiment for saving proxy files: `-Djdk.proxy.ProxyGenerator.saveGeneratedFiles=true` (depends on whether
  JITWatch can find the saved files via the classpath).

### 2. `ClassNotFoundException: default java.lang.Object` — Real JITWatch Bug

Example from `console.log`:

```text
modifiers : public
class     : org.springframework.beans.factory.config.BeanPostProcessor
returnType: default java.lang.Object
memberName: postProcessAfterInitialization
paramTypes: java.lang.Object,java.lang.String
java.lang.ClassNotFoundException: default java.lang.Object
```

In Spring 7, `BeanPostProcessor` and `InstantiationAwareBeanPostProcessor` have interface default methods. `javap`
prints them as:

```text
public default java.lang.Object postProcessAfterInitialization(java.lang.Object, java.lang.String);
```

JITWatch (`MemberSignatureParts.fromBytecodeSignature`) does not recognize the `default` modifier, so its greedy regex
captures `default` into the return type and tries to load a class named `default java.lang.Object`. This produces the
stack trace in `AbstractMetaMember.matchesSignature` and then `No bytecode for ...: MEMBER_NOT_FOUND` in
`ClassBytecodeResolver`.

- This is a JITWatch bug (Java 8+ interface default methods), not a Spring issue.
- It is fixable in JITWatch: add `default` to the modifiers or strip it before the return type.
- Current impact: those methods still appear in the report with compilation entries, but bytecode metrics are missing
  (`null`): size, instruction count, exception table, line table.

### 3. `No MetaClass found for inner Class ...$...` — JITWatch Model Warning

Example:

```text
WRN com.chrisnewland.jitwatch.model.MetaClass No MetaClass found for inner Class org.springframework.beans.factory.support.AbstractAutowireCapableBeanFactory$CreateFromClassBeanDefinition
```

JITWatch could not match some inner classes to the model; usually these are classes that were not loaded/compiled in
this run, or synthetic/nested classes.

- Severity is `WRN`; it does not block the main analysis.
- On the JITWatch side this is a metadata model accuracy improvement rather than a critical fix.

### 4. `Found a <fragment> in the HotSpot log` — Truncated Log Tail

Example:

```text
WRN com.chrisnewland.jitwatch.core.TagProcessor Found a <fragment> in the HotSpot log.
The VM exited before the hotspot log was fully written. JIT information may have been lost.
```

At the end of `hotspot.log` there is a truncated final `<task>` inside a `<fragment>`: the application was stopped while
the JVM was still writing the log. JITWatch warns that the tail may be incomplete.

- This is not a JITWatch bug and not a Spring-specific issue.
- It is fixed at log-generation time: let the application shut down cleanly. Otherwise only the final truncated record
  is lost.

### 5. `JavapProcess` Noise and Slowness — Not an Error

Example:

```text
INF com.chrisnewland.jitwatch.loader.BytecodeLoader Could not fetch bytecode via reflection, trying Process
INF com.chrisnewland.jitwatch.process.runtime.RuntimeJava JavapProcess() executablePath: C:\Users\Alex\.jdks\corretto-17.0.21.1\bin\javap.exe
```

On JDK 17, JITWatch's in-process `ReflectionJavap` cannot access `com.sun.tools.javap.JavapTask` in module `jdk.jdeps`
and falls back to spawning a new `javap.exe` process per class with the full classpath. That takes roughly a second per
class and makes parsing very slow.

Start the API server with:

```text
java --add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED -cp "target/classes;target/deps/*;lib/*" com.observe.ApiServer
```

Then JITWatch disassembles classes in-process and no `JavapProcess` lines appear. If the flag is missing, JIT
Observatory logs a warning at startup. In addition, report extraction now fetches each class's bytecode once and caches
it (including failures), instead of re-resolving through `MetaClass.getClassBytecode`, which eagerly loaded inner
classes.

Measured on the 88 MB Spring log (`demo_jitlog_spring/hotspot.log`) with Corretto 17: full parse completed in about 54
seconds with zero external `javap` processes and status `OK` (compared with minutes when spawning `javap` per class).

### 6. Other Messages in `console.log`

- `StartupReconciliation ... Marking session FAILED ... reason=upload was interrupted by restart` — a previous
  unfinished upload from an earlier server run. Standard reconciliation behavior.
- `Process finished with exit code -1` — the server was stopped manually during parsing; not an application exception.

## Can JIT Logs Still Be Analyzed Normally?

Yes. These messages do not mean parsing failed:

- core HotSpot data (methods, compilations, inlining, timings) is read;
- bytecode metrics are missing only for runtime proxies and interface default methods affected by the JITWatch bug;
- the truncated log tail may lose the final compilation.

## Additional Note: hotspot.log Generation Flags

`vm_arguments` contains `-XX:TieredStopAtLevel=1`. As a result, the log contains only C1 compilations: about 3722 C1
nmethods and 0 C2. If C2 optimization analysis is required, this flag must be removed.

Also, `-XX:+PrintAssembly` produced no assembly output in this log: there are no `Decoding compiled method` markers.

## Hidden/Dynamic Class Files Warning (Lambda Proxies)

JITWatch can report:

```text
+-----------------------------------------------------------+
| WARNING: Hidden/dynamic class files could not be located. |
+-----------------------------------------------------------+
Re-run with the appropriate JVM flag(s), then add the dump
directory to Class locations in JITWatch configuration.

Lambda proxy classes (JDK 17, hidden-class backed):
  -Djdk.internal.lambda.dumpProxyClasses=/your/dump/dir
  Add that directory to Class locations.
+-----------------------------------------------------------+
```

### Meaning

JITWatch saw lambda proxy classes in the compilation log, but could not find their dumped `.class` files in the
configured class locations.

On JDK 15+, lambda proxy classes are hidden classes (`Foo$$Lambda$123/0x...`). They do not exist as normal class files
on the classpath, so `Class.forName` cannot load them. The JVM must dump them while generating the log.

The earlier `demo_jitlog_spring/hotspot.log` used these flags:

```text
-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles=true
-Djdk.invoke.MethodHandle.dumpClassFiles=true
```

Those are the newer JDK 21+ mechanism. On Corretto 17 they do nothing. A test with
`-Djdk.invoke.LambdaMetafactory.dumpProxyClassFiles=true` on Corretto 17 produced no `.class` files, which explains the
warning.

### Fix for JDK 17

Use:

```text
-XX:+UnlockDiagnosticVMOptions
-XX:+LogCompilation
-Djdk.internal.lambda.dumpProxyClasses=C:\path\to\lambda-proxy-dump
-XX:LogFile=hotspot.log
```

Then:

1. Create the dump directory before starting the app.
2. Start the Spring app with `-Djdk.internal.lambda.dumpProxyClasses=C:\path\to\lambda-proxy-dump`.
3. Make JITWatch/Observatory see that directory:
    - **JIT Observatory API:** no extra classpath entry is needed; `ClassLocationConfigurer` reads
      `jdk.internal.lambda.dumpProxyClasses` from the log properties and adds it to class locations automatically.
    - **JITWatch desktop UI:** add the same directory under **Class locations**.
4. Use the dump directory from the same run as the log — hidden lambda names/addresses change between runs.

Verified on Corretto 17: `-Djdk.internal.lambda.dumpProxyClasses=<dir>` writes files such as
`LambdaDumpTest$$Lambda$1.class`, which matches the filenames JITWatch looks for.

### JITWatch 1.7.0 hidden-class loader error

Adding the dump directory to class locations in JITWatch 1.7.0 can fail with:

```text
java.lang.IllegalAccessError: class org.springframework...Foo$$Lambda$215 cannot access its
superinterface ...$ElementCharPredicate
```

JITWatch defines each dumped hidden class in a new child `ByteArrayClassLoader`; when the lambda implements a
package-private interface loaded by the parent loader, the JVM rejects the access and the exception escapes as
`422 INVALID_LOG`. JIT Observatory's `CapturingHotSpotLogParser` catches that `LinkageError` so the class is skipped
instead of failing the parse. Without this guard, leave the dump directory out of class locations and accept the
hidden-class warning.

### Impact and limitations

- Without the dump directory the warning is **not fatal**: parsing continues.
- JIT Observatory marks the session `WARN` rather than `OK`, and bytecode metadata for those lambda proxy classes is
  missing.
- With the dump directory auto-detected (or configured) and the parser guard in place, the warning is suppressed; lambda
  classes that cannot be linked are skipped without bytecode metadata.
- If the warning also mentions `Lookup.defineHiddenClass classes` on JDK 17, there is no standard JVM flag to dump
  those; they require instrumentation/JVMTI, so that part is not fixable via flags.
- Nothing needs fixing in JITWatch for the core behavior; it is expected. A possible JITWatch improvement is to read the
  dump directory directly from the log's `jdk.internal.lambda.dumpProxyClasses` property instead of requiring manual
  Class locations (JIT Observatory already performs this auto-pickup in `ClassLocationConfigurer`).
- The current `demo_jitlog_spring/hotspot.log` (~1.3 MB) contains no `$$Lambda` lines, so the warning likely came from
  an older/larger run or a previous class-locations configuration.

## What Should Be Fixed

1. **JITWatch**: parse the `default` modifier for interface default methods
   (`MemberSignatureParts.fromBytecodeSignature` / modifier map).
2. **JITWatch**: lower the log level for runtime-generated proxies (`jdk.proxy2.$Proxy*`).
3. **Log generation**: remove `-XX:TieredStopAtLevel=1` if C2 is needed, and shut the application down cleanly to avoid
   `<fragment>`.
4. **Log generation for JDK 17 lambdas**: use `-Djdk.internal.lambda.dumpProxyClasses=<dir>` and expose that directory
   to JITWatch/Observatory.
5. **Performance (fixed)**: start the JVM with `--add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED` so JITWatch
   uses in-process javap instead of spawning `javap.exe` per class; `ClassLocationConfigurer` also auto-detects the
   lambda dump
   directory from the log properties.

## Not a Bug / Not Fixable via Classpath

- Missing bytecode for Spring runtime-generated JDK proxies.
- Warnings about individual inner classes that were never loaded/compiled in this run.
- The `<fragment>` warning caused by force-stopping the JVM.
