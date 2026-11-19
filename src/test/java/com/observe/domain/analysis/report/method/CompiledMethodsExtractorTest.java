package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.*;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.ParserFactory;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.analysis.parser.configuration.SessionParserConfigurer;
import com.observe.domain.session.dto.MethodDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CompiledMethodsExtractor over a parsed log")
class CompiledMethodsExtractorTest {

    private static final String LOG = """
        <?xml version='1.0' encoding='UTF-8'?>
        <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
        <vm_version>
        <name>
        OpenJDK 64-Bit Server VM
        </name>
        <release>
        21.0.2+13-LTS
        </release>
        <info>
        OpenJDK 64-Bit Server VM (21.0.2+13-LTS) for windows-amd64 JRE (21.0.2+13-LTS), built on 2026-01-20T00:00:00Z
        </info>
        </vm_version>
        <tty>
        <task_queued compile_id='1' method='com.observe.probe.Events compiled (I)I' bytes='9' count='10000' iicount='10000' level='3' stamp='0.100'/>
        <nmethod compile_id='1' compiler='c2' level='4' entry='0x000001' size='120' address='0x000001' method='com.observe.probe.Events compiled (I)I' stamp='0.110'/>
        <task compile_id='1' method='com.observe.probe.Events compiled (I)I' bytes='9' count='10000' iicount='10000' level='4' stamp='0.111'>
        <task_done success='1' nmsize='256' stamp='0.112'/>
        </task>
        <task_queued compile_id='2' method='com.observe.probe.Events compiled (I)I' bytes='9' count='20000' iicount='20000' level='4' stamp='0.200'/>
        <task compile_id='2' method='com.observe.probe.Events compiled (I)I' bytes='9' count='20000' iicount='20000' level='4' stamp='0.201'>
        <failure reason='hot method'/>
        <task_done success='0' stamp='0.202'/>
        </task>
        <task_queued compile_id='3' method='com.observe.probe.Events queued ()V' bytes='1' count='100' iicount='100' level='1' stamp='0.300'/>
        </tty>
        <hotspot_log_done method_count='3' stamps='0.400'/>
        </hotspot_log>
        """;

    @TempDir
    private Path tempDir;

    private CompiledMethodsInfo info;

    @BeforeEach
    void parseLog() throws Exception {
        compileProbeClass();
        Path logFile = tempDir.resolve("hotspot.log");
        Files.writeString(logFile, LOG);

        ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, new ParseCollector());
        ParseConfiguration configuration = new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), tempDir.toString());
        SessionParserConfigurer.configure(parser, logFile, configuration);
        parser.processLogFile(logFile.toFile(), new ParseCollector());

        info = new CompiledMethodsExtractor(parser).buildCompiledMethods();
    }

    @Test
    @DisplayName("every method with a compilation is reported, sorted by class then signature")
    void test_methods_are_collected_and_sorted() {
        assertThat(info.getMethods())
            .extracting(CompiledMethodInfo::getMemberSignature)
            .containsExactly(
                "com.observe.probe.Events.compiled",
                "com.observe.probe.Events.queued"
            );
    }

    @Test
    @DisplayName("a member's fields, bytecode flags and compilations are mapped as recorded")
    void test_method_identity_and_compilations() {
        CompiledMethodInfo compiled = method("compiled");

        assertThat(compiled.getClassSignature()).isEqualTo("com.observe.probe.Events");
        assertThat(compiled.getMemberName()).isEqualTo("compiled");
        assertThat(compiled.getReturnTypeName()).isEqualTo("int");
        assertThat(compiled.getParamTypeNames()).containsExactly("int");
        assertThat(compiled.isConstructor()).isFalse();
        assertThat(compiled.isCompiled()).isTrue();
        assertThat(compiled.isMissingClassDefinition()).isFalse();
        assertThat(compiled.getCompilations()).hasSize(2);
        assertThat(compiled.getCompilerCountsSum()).isEqualTo(2);
        assertThat(compiled.isEmitted()).isTrue();
        assertThat(compiled.getEmittedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("the last compilation drives the last accessors")
    void test_last_compilation_wins() {
        CompiledMethodInfo compiled = method("compiled");

        assertThat(compiled.getLastCompilationStatus()).isEqualTo(CompilationStatus.FAILED);
        assertThat(compiled.getLastFailureReason()).isEqualTo("hot method");
        assertThat(compiled.getLastCompiler()).isEqualTo(Compiler.STALE_TASK);
        assertThat(compiled.getCompilerCounts())
            .extracting(MethodDto.CompilerCompilationCount::compiler)
            .containsExactly(Compiler.C2, Compiler.STALE_TASK);
    }

    @Test
    @DisplayName("a never-finished compilation stays queued and unfinished")
    void test_queued_only_method() {
        CompiledMethodInfo queued = method("queued");

        assertThat(queued.isCompiled()).isFalse();
        assertThat(queued.getLastCompilationStatus()).isEqualTo(CompilationStatus.QUEUED);
        assertThat(queued.getLastLevel()).isEqualTo(Level.LEVEL_1);
        assertThat(queued.getLastiicount()).isEqualTo(100L);
        assertThat(queued.getLastNativeSize()).isNull();
        assertThat(queued.getLastCompilationKind()).isNull();
        assertThat(queued.getLastFailureReason()).isNull();
        assertThat(queued.lastCompilation().isUnfinished()).isTrue();
    }

    @Test
    @DisplayName("aggregate counters add up across methods and compilations")
    void test_aggregate_counters() {
        assertThat(info.getCompiledMemberCount()).isEqualTo(1);
        assertThat(info.getCompilationCount()).isEqualTo(3);
        assertThat(info.getEmittedCount()).isEqualTo(1);
        assertThat(info.getFailedCount()).isEqualTo(1);
        assertThat(info.getC1Count()).isZero();
        assertThat(info.getC2Count()).isEqualTo(1);
        assertThat(info.getC2nCount()).isZero();
        assertThat(info.getOsrCount()).isZero();
        assertThat(info.getUnfinishedCount()).isEqualTo(1);
        assertThat(info.getNativeBytesKnown()).isEqualTo(256L);
        assertThat(info.getUnknownNativeSizeCount()).isEqualTo(2);
    }

    private CompiledMethodInfo method(String memberName) {
        return info.getMethods().stream()
            .filter(method -> method.getMemberSignature().endsWith("." + memberName))
            .findFirst()
            .orElseThrow();
    }

    private void compileProbeClass() throws IOException {
        Path sources = Files.createDirectories(tempDir.resolve("src/main/java/com/observe/probe"));
        Path classes = Files.createDirectories(tempDir.resolve("target/classes"));
        Path sourceFile = sources.resolve("Events.java");
        Files.writeString(sourceFile, """
            package com.observe.probe;
            public class Events {
                public int compiled(int value) {
                    return value * 2;
                }
                public void queued() {
                }
            }
            """);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).as("Tests must run on a JDK so they can compile an isolated probe class").isNotNull();
        assertThat(compiler.run(null, null, null, "-d", classes.toString(), sourceFile.toString())).isZero();
    }
}
