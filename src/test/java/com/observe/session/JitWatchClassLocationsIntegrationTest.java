package com.observe.session;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.bytecode.BytecodeInstruction;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.analysis.parser.*;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compares snapshots of JITWatch's actual final JITDataModel for the same log
 * under different class/source location configurations.
 */
class JitWatchClassLocationsIntegrationTest {

    private static final String PROBE_CLASS = "com.observe.probe.ProbeOuter$Nested";
    private static final String PROBE_METHOD = "compiledMethod";

    @TempDir
    Path tempDir;

    private Path sources;
    private Path classes;
    private Path logFile;

    @BeforeEach
    void compileProbeClassAndCreateLog() throws IOException {
        sources = Files.createDirectories(tempDir.resolve("src/main/java"));
        classes = Files.createDirectories(tempDir.resolve("target/classes"));

        Path packageDir = Files.createDirectories(sources.resolve("com/observe/probe"));
        Path sourceFile = packageDir.resolve("ProbeOuter.java");
        Files.writeString(sourceFile, """
            package com.observe.probe;
            
            public class ProbeOuter {
                public static class Nested {
                    public int compiledMethod(int value) {
                        return value + 1;
                    }
                }
            }
            """);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler)
            .as("Tests must run on a JDK so they can compile an isolated probe class")
            .isNotNull();

        int exitCode = compiler.run(null, null, null,
            "-d", classes.toString(),
            sourceFile.toString());
        assertThat(exitCode).as("javac exit code").isZero();
        assertThat(classes.resolve("com/observe/probe/ProbeOuter$Nested.class")).exists();

        logFile = tempDir.resolve("probe-hotspot.log");
        String classLocation = classes.toFile().toURI().toString();
        Files.writeString(logFile, """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='1.2' time_ms='0'>
            <tty>
            [Loaded %s from %s]
            <task_queued compile_id='1' method='%s %s (I)I' bytes='2' count='100' iicount='100' level='3' stamp='0.1'/>
            <nmethod compile_id='1' method='%s %s (I)I' compiler='c2' level='4' stamp='0.2' address='0x1000' size='64' entry='0x1000'/>
            </tty>
            </hotspot_log>
            """.formatted(PROBE_CLASS, classLocation, PROBE_CLASS, PROBE_METHOD, PROBE_CLASS, PROBE_METHOD));
    }

    @Test
    void sourceLocationsDoNotChangeFinalJitWatchModel() throws Exception {
        ModelSnapshot withSources = parse("classes+sources", List.of(classes.toString()), List.of(sources.toString())).model();
        ModelSnapshot withoutSources = parse("classes-only", List.of(classes.toString()), List.of()).model();

        // Source paths are for source lookup; they should not change JITDataModel contents.
        assertThat(withSources).isEqualTo(withoutSources);
        assertCompiledProbeExists(withSources);
    }

    @Test
    void classLocationsChangeFinalJitWatchModel() throws Exception {
        ModelSnapshot withClasses = parse("classes-only", List.of(classes.toString()), List.of()).model();
        ModelSnapshot withoutClasses = parse("no-locations", List.of(), List.of()).model();

        // The configured class directory lets JITWatch resolve the nested class,
        // its reflected method, the compilation record, and both JIT events.
        assertCompiledProbeExists(withClasses);

        // With no class directory, the same log still parses, but its application
        // class/method cannot be materialized in PackageManager / JITDataModel.
        assertThat(withoutClasses.classNames()).doesNotContain(PROBE_CLASS);
        assertThat(withoutClasses.probeClass()).isNull();
        assertThat(withoutClasses.events()).isEmpty();
        assertThat(withoutClasses.hasParseError()).isFalse();

        // Compare the complete snapshots of the public model data captured below.
        assertThat(withClasses).isNotEqualTo(withoutClasses);
    }

    @Test
    void sourceLocationsAloneDoNotChangeModelComparedWithNoLocations() throws Exception {
        ModelSnapshot sourcesOnly = parse("sources-only", List.of(), List.of(sources.toString())).model();
        ModelSnapshot noLocations = parse("no-locations", List.of(), List.of()).model();

        assertThat(sourcesOnly).isEqualTo(noLocations);
        assertThat(sourcesOnly.classNames()).doesNotContain(PROBE_CLASS);
        assertThat(sourcesOnly.events()).isEmpty();
    }

    private ParseResult parse(String scenario, List<String> classLocations, List<String> sourceLocations)
        throws SessionParseException {
        ParseCollector collector = new ParseCollector();
        ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, collector);

        AnalysisPropertiesConfiguration configuration = AnalysisPropertiesConfiguration.of(
            classLocations,
            sourceLocations,
            tempDir.toString(),
            null,
            false,
            null
        );
        SessionParserConfigurer.ResolvedLocations resolved =
            SessionParserConfigurer.configure(parser, logFile, configuration);

        try {
            parser.processLogFile(logFile.toFile(), collector);
        } catch (Exception e) {
            throw new SessionParseException("JITWatch failed to process the integration-test log", e);
        }

        if (!classLocations.isEmpty()) {
            MetaClass probe = parser.getModel().getPackageManager().getMetaClass(PROBE_CLASS);
            assertThat(probe).isNotNull();
            ClassBC bytecode = probe.getClassBytecode(parser.getModel(), parser.getConfig().getAllClassLocations());
            assertThat(bytecode).isNotNull();
            IMetaMember method = probe.getMetaMembers().stream()
                .filter(member -> PROBE_METHOD.equals(member.getMemberName())).findFirst().orElseThrow();
            assertThat(bytecode.getMemberBytecode(method)).isNotNull();
            assertThat(bytecode.getMemberBytecode(method).getInstructions()).isNotEmpty();
        }
        ModelSnapshot snapshot = snapshot(parser);
        System.out.printf("JITWatch final model [%s]:%n%s%n", scenario, snapshot);
        System.out.printf("JITWatch class-to-bytecode trace [%s]:%n%s%n", scenario, describeProbe(parser));
        System.out.printf("JITWatch parser diagnostics [%s]: parseErrors=%s, messages=%s%n",
            scenario, collector.errors(), collector.messages());

        return new ParseResult(snapshot, resolved.classLocations(), resolved.sourceLocations(), resolved.warnings());
    }

    /**
     * Prints the exact chain from configured paths to the probe method in the
     * JITDataModel, its compilation/events, and its class-file bytecode.
     */
    private String describeProbe(ILogParser parser) {
        StringBuilder out = new StringBuilder();
        var config = parser.getConfig();
        var model = parser.getModel();

        out.append("configured classLocations: ")
            .append(config.getConfiguredClassLocations()).append('\n');
        out.append("classpath parsed from log: ")
            .append(parser.getParsedClasspath() == null
                ? List.of()
                : parser.getParsedClasspath().getClassLocations())
            .append('\n');
        out.append("all bytecode lookup locations: ")
            .append(config.getAllClassLocations()).append('\n');
        out.append("sourceLocations (UI only): ")
            .append(config.getSourceLocations()).append('\n');

        MetaClass metaClass = model.getPackageManager().getMetaClass(PROBE_CLASS);
        if (metaClass == null) {
            out.append("JITDataModel MetaClass: NOT FOUND: ").append(PROBE_CLASS);
            return out.toString();
        }

        out.append("JITDataModel MetaClass: ")
            .append(metaClass.getFullyQualifiedName())
            .append("; hasCompiledMethods=")
            .append(metaClass.hasCompiledMethods()).append('\n');

        List<IMetaMember> probeMembers = metaClass.getMetaMembers().stream()
            .filter(member -> PROBE_METHOD.equals(member.getMemberName()))
            .toList();

        for (IMetaMember member : probeMembers) {
            out.append("  MetaMember: ").append(member.getFullyQualifiedMemberName())
                .append("; compiled=").append(member.isCompiled()).append('\n');

            for (Compilation compilation : member.getCompilations()) {
                out.append("    Compilation id=").append(compilation.getCompileID())
                    .append("; compiler=").append(compilation.getCompiler())
                    .append("; level=").append(compilation.getLevel())
                    .append("; queuedAttributes=").append(compilation.getQueuedAttributes())
                    .append("; compiledAttributes=").append(compilation.getCompiledAttributes())
                    .append('\n');
            }

            out.append("    JIT events:\n");
            model.getEventListCopy().stream()
                .filter(event -> event.getEventMember() != null)
                .filter(event -> member.getFullyQualifiedMemberName()
                    .equals(event.getEventMember().getFullyQualifiedMemberName()))
                .forEach(event -> out.append("      ")
                    .append(event.getEventType())
                    .append(" at ").append(event.getStamp()).append('\n'));
        }

        ClassBC classBytecode = metaClass.getClassBytecode(model, config.getAllClassLocations());
        if (classBytecode == null) {
            out.append("ClassBC: NOT FOUND in the available class locations.\n");
        } else {
            out.append("ClassBC loaded for: ")
                .append(classBytecode.getFullyQualifiedClassName()).append('\n');
            for (IMetaMember member : probeMembers) {
                MemberBytecode bytecode = classBytecode.getMemberBytecode(member);
                if (bytecode == null) {
                    out.append("  Bytecode not found for: ")
                        .append(member.getFullyQualifiedMemberName()).append('\n');
                    continue;
                }
                out.append("  Bytecode for ")
                    .append(member.getFullyQualifiedMemberName()).append(':').append('\n');
                for (BytecodeInstruction instruction : bytecode.getInstructions()) {
                    out.append("    ").append(instruction.getOffset())
                        .append(": ").append(instruction.getComment()).append('\n');
                }
            }
        }
        return out.toString();
    }

    /**
     * Captures the actual public JITDataModel contents, not only ParserInfo.
     */
    private ModelSnapshot snapshot(ILogParser parser) {
        var model = parser.getModel();
        List<ClassSnapshot> modelClasses = new ArrayList<>();
        for (MetaPackage root : model.getPackageManager().getRootPackages()) {
            collectClasses(root, modelClasses);
        }
        modelClasses.sort(Comparator.comparing(ClassSnapshot::fullyQualifiedName));

        MetaClass probe = model.getPackageManager().getMetaClass(PROBE_CLASS);
        ClassSnapshot probeSnapshot = probe == null ? null : snapshotClass(probe);

        List<EventSnapshot> events = model.getEventListCopy().stream()
            .map(event -> new EventSnapshot(
                event.getStamp(),
                String.valueOf(event.getEventType()),
                event.getEventMember() == null ? null : event.getEventMember().getFullyQualifiedMemberName()))
            .toList();

        List<CodeCacheSnapshot> codeCacheEvents = model.getCodeCacheEvents().stream()
            .map(event -> new CodeCacheSnapshot(
                event.getStamp(),
                String.valueOf(event.getEventType()),
                event.getNativeCodeSize(),
                event.getFreeCodeCache(),
                event.getCompilation() == null ? null : event.getCompilation().getCompileID()))
            .toList();

        List<CompilerThreadSnapshot> compilerThreads = model.getCompilerThreads().stream()
            .map(this::snapshotThread)
            .toList();

        return new ModelSnapshot(
            model.getJDKMajorVersion(),
            model.getBaseTimestamp(),
            model.getEndOfLogTag() != null,
            modelClasses.stream().map(ClassSnapshot::fullyQualifiedName).toList(),
            modelClasses,
            probeSnapshot,
            events,
            codeCacheEvents,
            compilerThreads,
            snapshotStats(model.getJITStats()),
            parser.hasParseError()
        );
    }

    private void collectClasses(MetaPackage metaPackage, List<ClassSnapshot> target) {
        if (metaPackage == null) {
            return;
        }
        if (metaPackage.getPackageClasses() != null) {
            for (MetaClass metaClass : metaPackage.getPackageClasses()) {
                target.add(snapshotClass(metaClass));
            }
        }
        if (metaPackage.getChildPackages() != null) {
            for (MetaPackage child : metaPackage.getChildPackages()) {
                collectClasses(child, target);
            }
        }
    }

    private ClassSnapshot snapshotClass(MetaClass metaClass) {
        List<MemberSnapshot> members = metaClass.getMetaMembers().stream()
            .map(this::snapshotMember)
            .sorted(Comparator.comparing(MemberSnapshot::fullyQualifiedName))
            .toList();
        return new ClassSnapshot(
            metaClass.getFullyQualifiedName(),
            metaClass.isInterface(),
            metaClass.isMissingDef(),
            metaClass.hasClassBytecode(),
            metaClass.hasCompiledMethods(),
            members
        );
    }

    private MemberSnapshot snapshotMember(IMetaMember member) {
        List<CompilationSnapshot> compilations = member.getCompilations().stream()
            .map(this::snapshotCompilation)
            .toList();
        return new MemberSnapshot(
            member.getFullyQualifiedMemberName(),
            member.isCompiled(),
            compilations
        );
    }

    private CompilationSnapshot snapshotCompilation(Compilation compilation) {
        return new CompilationSnapshot(
            compilation.getCompileID(),
            compilation.getCompiler(),
            compilation.getLevel(),
            compilation.getStampTaskQueued(),
            compilation.getStampNMethodEmitted(),
            compilation.getNativeAddress(),
            compilation.getEntryAddress(),
            compilation.getQueuedAttributes(),
            compilation.getCompiledAttributes()
        );
    }

    private CompilerThreadSnapshot snapshotThread(CompilerThread thread) {
        return new CompilerThreadSnapshot(
            thread.getThreadId(),
            thread.getThreadName(),
            thread.getCompilations().stream().map(Compilation::getCompileID).toList(),
            thread.getLargestNativeSize(),
            thread.getLargestBytecodeSize(),
            thread.getEarliestQueuedTime(),
            thread.getLatestNMethodEmittedTime()
        );
    }

    private StatsSnapshot snapshotStats(JITStats stats) {
        return new StatsSnapshot(
            stats.getCountPrivate(), stats.getCountProtected(), stats.getCountPublic(),
            stats.getCountStatic(), stats.getCountFinal(), stats.getCountSynchronized(),
            stats.getCountStrictfp(), stats.getCountNative(), stats.getCountCompilerThreads(),
            stats.getCountAbstract(), stats.getCountOSR(), stats.getCountC1(), stats.getCountC2(),
            stats.getCountC2N(), stats.getCountClass(), stats.getCountMethod(),
            stats.getCountConstructor(), stats.getTotalCompileTime(), stats.getTotalCompiledMethods(),
            stats.getNativeBytes()
        );
    }

    private void assertCompiledProbeExists(ModelSnapshot model) {
        assertThat(model.classNames()).contains(PROBE_CLASS);
        assertThat(model.probeClass()).isNotNull();
        assertThat(model.probeClass().hasCompiledMethods()).isTrue();
        assertThat(model.probeClass().members().stream()
            .map(MemberSnapshot::fullyQualifiedName)).anyMatch(name -> name.contains(PROBE_METHOD));

        MemberSnapshot method = model.probeClass().members().stream()
            .filter(member -> member.fullyQualifiedName().contains(PROBE_METHOD))
            .findFirst()
            .orElseThrow();
        assertThat(method.compiled()).isTrue();
        assertThat(method.compilations()).extracting(CompilationSnapshot::compileId).containsExactly("1");
        assertThat(model.events()).hasSize(2);
        assertThat(model.hasParseError()).isFalse();
    }

    private record ParseResult(ModelSnapshot model,
                               List<String> classLocations,
                               List<String> sourceLocations,
                               List<String> warnings) {
    }

    private record ModelSnapshot(int jdkMajorVersion,
                                 long baseTimestamp,
                                 boolean hasEndOfLogTag,
                                 List<String> classNames,
                                 List<ClassSnapshot> classes,
                                 ClassSnapshot probeClass,
                                 List<EventSnapshot> events,
                                 List<CodeCacheSnapshot> codeCacheEvents,
                                 List<CompilerThreadSnapshot> compilerThreads,
                                 StatsSnapshot stats,
                                 boolean hasParseError) {
    }

    private record ClassSnapshot(String fullyQualifiedName,
                                 boolean interfaceType,
                                 boolean missingDefinition,
                                 boolean hasBytecode,
                                 boolean hasCompiledMethods,
                                 List<MemberSnapshot> members) {
    }

    private record MemberSnapshot(String fullyQualifiedName,
                                  boolean compiled,
                                  List<CompilationSnapshot> compilations) {
    }

    private record CompilationSnapshot(String compileId,
                                       String compiler,
                                       int level,
                                       long queuedStamp,
                                       long nmethodStamp,
                                       String nativeAddress,
                                       String entryAddress,
                                       Map<String, String> queuedAttributes,
                                       Map<String, String> compiledAttributes) {
    }

    private record EventSnapshot(long stamp, String eventType, String member) {
    }

    private record CodeCacheSnapshot(long stamp,
                                     String eventType,
                                     long nativeCodeSize,
                                     long freeCodeCache,
                                     String compileId) {
    }

    private record CompilerThreadSnapshot(String id,
                                          String name,
                                          List<String> compilationIds,
                                          long largestNativeSize,
                                          long largestBytecodeSize,
                                          long earliestQueuedTime,
                                          long latestNMethodEmittedTime) {
    }

    private record StatsSnapshot(long privateCount,
                                 long protectedCount,
                                 long publicCount,
                                 long staticCount,
                                 long finalCount,
                                 long synchronizedCount,
                                 long strictfpCount,
                                 long nativeCount,
                                 long compilerThreadCount,
                                 long abstractCount,
                                 long osrCount,
                                 long c1Count,
                                 long c2Count,
                                 long c2nCount,
                                 long classCount,
                                 long methodCount,
                                 long constructorCount,
                                 long totalCompileTime,
                                 long totalCompiledMethods,
                                 long nativeBytes) {
    }
}
