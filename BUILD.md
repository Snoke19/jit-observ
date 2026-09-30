# Building and running

## The normal way

```bash
mvn -q package
java -cp "target/classes;lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" com.observe.Main --log hotspot.log
```

The `lib/` jar is a local binary dependency and is deliberately **not** declared in
`pom.xml`. Add it yourself, or use the commands below.

## Without Maven

Any Java 11+ compiler works. The classpath is just the JITWatch jar:

```bash
javac -cp lib/jitwatch-ui-1.7.0-shaded-win-x64.jar -d target/classes src/main/java/com/observe/*.java

java -cp "target/classes:lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" \
     com.observe.Main --log hotspot.log
```

## Put the application classes on the classpath

JITWatch can only report on a class if it can load that class's bytecode. Without
this, application classes are missing from the model and the member list looks
incomplete. Section 1.3 of the report prints the classpath JITWatch actually sees.

```bash
java -cp "target/classes:your-app.jar:lib/jitwatch-ui-1.7.0-shaded-win-x64.jar" \
     com.observe.Main --log hotspot.log --filter com.yourpackage
```

## Assembly

Machine code is only produced when the `hsdis` disassembler library is present.
Section 1.4 reports whether it was found. Without it the report is still complete
apart from disassembly.

## Known limits of the source data

Some `JITStats` counters (`compiledByC1`, `compiledByC2`, `totalCompiledMethods`)
can read `0` even though the log clearly contains those compilations. JITWatch
only increments them for members it could resolve; classes that fail to load
leave the counters at zero. Section 6 and the tag census in section 7 are derived
from the log itself and are unaffected.

On stderr you will see many `ClassNotFoundException` lines from
`com.chrisnewland.jitwatch.util.ParseUtil`. That is JITWatch's bytecode loader
reporting classes it cannot find, not a failure of this tool.
