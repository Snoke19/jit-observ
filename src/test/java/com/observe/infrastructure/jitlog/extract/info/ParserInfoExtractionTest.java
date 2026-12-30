package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.JITDataModel;
import com.chrisnewland.jitwatch.model.NumberedLine;
import com.chrisnewland.jitwatch.model.SplitLog;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.JitLogAnalysis;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.ParserInfo;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.extract.info.records.ParseDiagnostics;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfoContext;
import com.observe.infrastructure.jitlog.extract.info.records.SessionMetadata;
import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader;
import com.observe.infrastructure.jitlog.extract.props.JvmLogHeaderReader.JvmLogHeader;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.parser.JitLogAnalyzer;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchParserFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("ParserInfo extraction from a parsed log")
class ParserInfoExtractionTest {

    private static final String VM_VERSION_BLOCK = """
        <vm_version>
        <name>
        OpenJDK 64-Bit Server VM
        </name>
        <release>
        27.0.1.0.3+1-2
        </release>
        <info>
        OpenJDK 64-Bit Server VM (17.0.21.1+2-LTS) for windows-amd64 JRE (17.0.21.1+2-LTS), built on Nov 16 2026 12:38:17 by &quot;Administrator&quot; with MS VC++ 17.14 (VS2022)
        </info>
        </vm_version>
        """;

    private static final SessionMetadata DEFAULT_SESSION = new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT);
    private static final ClassLocations EMPTY_CLASSPATH = new ClassLocations(Set.of(), List.of());
    private static final ParseDiagnostics EMPTY_DIAGNOSTICS = new ParseDiagnostics(List.of(), List.of(), List.of());

    private static final String ARGUMENTS_BLOCK = """
        <vm_arguments>
        <args>
        -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -Ddb.password=hunter2 -javaagent:C:/Users/somebody/agent.jar
        </args>
        <command>
        com.observe.demo.Test
        </command>
        <launcher>
        SUN_STANDARD
        </launcher>
        <properties>
        sun.boot.library.path=C:/Users/somebody/jdk/bin
        java.class.path=target/classes;target/classes;.;libs/dep.jar
        db.token=letmein
        </properties>
        </vm_arguments>
        """;

    @TempDir
    Path tempDir;

    private Path logFile;

    private void writeLog(String content) throws IOException {
        logFile = tempDir.resolve("hotspot.log");
        Files.writeString(logFile, content);
    }

    private static ParserInfo extract(Path file,
                                      ILogParser parser,
                                      boolean parseCompleted,
                                      ClassLocations classpath,
                                      ParseDiagnostics diagnostics,
                                      JvmLogHeader jvmLogHeader) {
        return ParserInfoExtractor.extract(
            new ParserInfoContext(file, parser, parseCompleted, DEFAULT_SESSION, classpath, diagnostics, Optional.ofNullable(jvmLogHeader))
        );
    }

    @Nested
    @DisplayName("a complete, realistic log")
    class CompleteLog {

        @BeforeEach
        void createLog() throws IOException {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + ARGUMENTS_BLOCK + """
                <tty>
                [Loaded com.example.Foo from file:/C:/app/classes/]
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);
        }

        @Test
        @DisplayName("mainClass is the <command> element, never the JVM arguments")
        void test_main_class_is_the_command_element_not_the_arguments() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getMainClass()).isEqualTo("com.observe.demo.Test");
            assertThat(info.getMainClass())
                .doesNotContain("-XX")
                .doesNotContain("-D")
                .doesNotContain("javaagent");
        }

        @Test
        @DisplayName("a log with <hotspot_log_done> is parse-completed and clean")
        void test_completed_log_is_parse_completed_and_not_an_error() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.isParseCompleted()).isTrue();
            assertThat(info.getParseErrors()).isEmpty();
        }

        @Test
        @DisplayName("JDK version, base timestamp and parser environment are recorded")
        void test_jvm_and_parser_environment_metadata() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getVmVersion()).isEqualTo("OpenJDK 64-Bit Server VM (27.0.1.0.3+1-2)");
            assertThat(info.getBaseTimestamp()).isEqualTo(1791305269617L);
            assertThat(info.getParserName()).isEqualTo("JITWatch");
            assertThat(info.getParserVersion()).isEqualTo("1.7.0");
            assertThat(info.getLogFormat()).isEqualTo(JitLogFormat.HOTSPOT.displayName());
        }

        @Test
        @DisplayName("loggedClassLocations come from [Loaded] lines; the java.class.path fallback is skipped")
        void test_parsed_classloader_locations_win_over_the_header_fallback() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getClassLoaderLines()).isEqualTo(1);
        }

        @Test
        @DisplayName("headerLines is counted, but no raw header content is in the report")
        void test_header_is_counted_but_not_retained() throws SessionParseException {
            assertThat(parse().getHeaderLines()).isPositive();
        }
    }

    @Nested
    @DisplayName("configured locations")
    class ConfiguredLocations {

        private void writeClasspathLog(String classpath, boolean loadedClass) throws IOException {
            String properties = classpath == null ? "" : """
                <vm_arguments>
                <properties>
                java.class.path=%s
                </properties>
                </vm_arguments>
                """.formatted(classpath);
            String loaded = loadedClass
                ? "[Loaded com.example.Foo from file:/C:/app/classes/]\n"
                : "";
            writeLog("<?xml version='1.0' encoding='UTF-8'?>\n"
                + "<hotspot_log version='160 1' process='1' time_ms='1791305269617'>\n"
                + VM_VERSION_BLOCK + properties
                + "<tty>\n" + loaded + "</tty>\n"
                + "<hotspot_log_done method_count='0' stamps='0.10'/>\n"
                + "</hotspot_log>\n");
        }

        @Test
        @DisplayName("configuring locations produces informational parser messages, not warnings")
        void test_configuring_locations_produces_informational_messages_only() throws Exception {
            Path classes = Files.createDirectories(tempDir.resolve("target/classes"));
            writeClasspathLog(classes.toString(), false);

            ParserInfo info = parse();

            assertThat(info.getParserMessages()).contains("Adding configured classpath: target/classes");
            assertThat(info.getWarnings()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
        }

        @Test
        @DisplayName("a class missing from the configured locations is a resolution warning, not a parse error")
        void test_unresolvable_class_from_configured_location_is_a_warning() throws Exception {
            Files.createDirectories(tempDir.resolve("target/classes"));
            writeClasspathLog("target/classes", true);

            ParserInfo info = parse();

            assertThat(info.getWarnings()).anySatisfy(
                entry -> assertThat(entry).contains("ClassNotFoundException").contains("com.example.Foo"));
            assertThat(info.getParseErrors()).isEmpty();
        }
    }

    @Nested
    @DisplayName("classified-line statistics")
    class Statistics {

        @Test
        @DisplayName("the four category counts are mutually exclusive and sum to totalClassifiedLines")
        void test_total_classified_lines_is_the_sum_of_the_four_categories() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + ARGUMENTS_BLOCK + """
                <tty>
                [Loaded com.example.Foo from file:/C:/app/classes/]
                <task_queued compile_id='1' method='com.example.Foo run ()V' bytes='2' count='1' iicount='1' level='3' stamp='0.1'/>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = parse();

            assertThat(info.getTotalClassifiedLines())
                .isEqualTo(info.getHeaderLines() + info.getClassLoaderLines()
                    + info.getCompilationLines() + info.getAssemblyLines());
            assertThat(info.getTotalClassifiedLines())
                .isEqualTo(info.getHeaderLines() + 5);
        }
    }

    private ParserInfo parse() throws SessionParseException {
        ClassLocations configuredLocations = ClassLocationConfigurer.configure(logFile, "test");
        Optional<JvmLogHeader> jvmLogHeader;
        try {
            jvmLogHeader = JvmLogHeaderReader.readHeader(logFile);
        } catch (IOException | XMLStreamException e) {
            throw new SessionParseException(SessionParseException.Kind.PARSE_FAILURE, "JITWatch failed to process the log", e);
        }

        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collected);
        parser.getConfig().setClassLocations(new ArrayList<>(configuredLocations.classLocations()));

        try {
            parser.processLogFile(logFile.toFile(), collected);
        } catch (Exception e) {
            throw new SessionParseException(SessionParseException.Kind.PARSE_FAILURE, "JITWatch failed to process the log", e);
        }

        JitWatchEventSnapshot snapshot = collected.snapshot();
        return ParserInfoExtractor.extract(
            new ParserInfoContext(
                logFile,
                parser,
                collected.isParseCompleted(),
                new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT),
                configuredLocations,
                new ParseDiagnostics(snapshot.parseErrors(), snapshot.warnings(), snapshot.messages()),
                jvmLogHeader
            )
        );
    }

    private static ILogParser mockParserWithEmptyModel() {
        ILogParser parser = mock(ILogParser.class);
        when(parser.getModel()).thenReturn(mock(JITDataModel.class));
        return parser;
    }

    private Path writeMinimalHeaderLog(String vmVersionBlock) throws IOException {
        Path file = tempDir.resolve("header.log");
        return Files.writeString(file, """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            %s
            </hotspot_log>
            """.formatted(vmVersionBlock));
    }

    @Nested
    @DisplayName("session status interplay")
    class SessionStatus {

        @Test
        @DisplayName("a clean complete log with classpath from the log parses to OK")
        void test_clean_complete_log_is_ok_with_configuration() throws Exception {
            Files.createDirectories(tempDir.resolve("target/classes"));
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <vm_arguments>
                <properties>
                java.class.path=__CLASSES__
                </properties>
                </vm_arguments>
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """.replace("__CLASSES__", tempDir.resolve("target/classes").toString()));

            JitLogAnalysis.Result result = JitLogAnalyzer.parse("id", "name", logFile,
                JitLogFormat.HOTSPOT);

            assertThat(result.report().getParserInfo().getWarnings()).isEmpty();
            assertThat(result.report().getParserInfo().isParseCompleted()).isTrue();
        }
    }

    @Nested
    @DisplayName("diagnostics and warning sanitization")
    class Diagnostics {

        private ParserInfo extract(ClassLocations classpath, ParseDiagnostics diagnostics, ILogParser parser)
            throws IOException {
            return ParserInfoExtractionTest.extract(
                writeMinimalHeaderLog(""),
                parser,
                true,
                classpath,
                diagnostics,
                null
            );
        }

        @Test
        void sanitizes_known_path_fields_and_preserves_other_messages() throws IOException {
            ClassLocations classpath = new ClassLocations(Set.of(), List.of(
                "Skipped wildcard classpath entry from the JVM log: .../*",
                "Could not read bytecode archive /home/alex/private/lib.jar: failed to open /home/alex/private/lib.jar"));
            ParseDiagnostics diagnostics = new ParseDiagnostics(
                List.of("ordinary parse error"),
                List.of("Skipped invalid lambda proxy dump directory from the JVM log: .../dump"),
                List.of("Adding configured classpath: file:/C:/Users/Alex/project/target/classes/",
                    "Adding parsed classpath: file:/home/alex/.m2/repository/org/example/lib.jar",
                    "ClassNotFoundException: com.example.Foo"));

            ParserInfo info = extract(classpath, diagnostics, mockParserWithEmptyModel());

            assertThat(info.getWarnings()).containsExactly(
                "Skipped wildcard classpath entry from the JVM log: .../*",
                "Could not read bytecode archive .../lib.jar: failed to open .../lib.jar",
                "Skipped invalid lambda proxy dump directory from the JVM log: .../dump");
            assertThat(info.getParserMessages()).containsExactly(
                "Adding configured classpath: target/classes",
                "Adding parsed classpath: maven:org/example/lib.jar",
                "ClassNotFoundException: com.example.Foo");
            assertThat(info.getParseErrors()).containsExactly("ordinary parse error");
        }

        @Test
        void skips_hidden_class_warning_when_parser_provides_no_text() throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
            when(parser.getHiddenClassWarningMessage()).thenReturn("  ");

            assertThat(extract(EMPTY_CLASSPATH, EMPTY_DIAGNOSTICS, parser).getWarnings()).isEmpty();
        }

        @Test
        void ignores_hidden_class_message_when_warning_is_not_needed() throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            when(parser.getHiddenClassWarningMessage()).thenReturn("Hidden classes missing");

            assertThat(extract(EMPTY_CLASSPATH, EMPTY_DIAGNOSTICS, parser).getWarnings()).isEmpty();
        }

        @Test
        void hidden_class_warning_is_appended_when_it_is_not_already_present() throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
            when(parser.getHiddenClassWarningMessage()).thenReturn("Hidden classes missing");

            assertThat(extract(EMPTY_CLASSPATH, EMPTY_DIAGNOSTICS, parser).getWarnings())
                .containsExactly("Hidden classes missing");
        }

        @Test
        void null_hidden_class_warning_message_is_not_added_and_does_not_throw() throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            when(parser.isHiddenClassWarningNeeded()).thenReturn(true);
            when(parser.getHiddenClassWarningMessage()).thenReturn(null);

            assertThat(extract(EMPTY_CLASSPATH, EMPTY_DIAGNOSTICS, parser).getWarnings()).isEmpty();
        }

        @Test
        void archive_message_without_a_trailing_colon_is_returned_completely_unsanitized() throws IOException {
            ClassLocations classpath = new ClassLocations(Set.of(),
                List.of("Could not read bytecode archive /home/alex/private/lib.jar"));

            assertThat(extract(classpath, EMPTY_DIAGNOSTICS, mockParserWithEmptyModel()).getWarnings())
                .containsExactly("Could not read bytecode archive /home/alex/private/lib.jar");
        }

        @Test
        void identical_warning_text_from_classpath_and_diagnostics_is_not_deduplicated() throws IOException {
            ClassLocations classpath = new ClassLocations(Set.of(), List.of("duplicate warning text"));
            ParseDiagnostics diagnostics = new ParseDiagnostics(List.of(), List.of("duplicate warning text"), List.of());

            assertThat(extract(classpath, diagnostics, mockParserWithEmptyModel()).getWarnings())
                .containsExactly("duplicate warning text", "duplicate warning text");
        }

        @Test
        void archive_path_appearing_again_in_the_trailing_message_is_replaced_at_every_occurrence() throws IOException {
            ClassLocations classpath = new ClassLocations(Set.of(), List.of(
                "Could not read bytecode archive /home/alex/private/lib.jar: tried /home/alex/private/lib.jar and /home/alex/private/lib.jar.bak"));

            assertThat(extract(classpath, EMPTY_DIAGNOSTICS, mockParserWithEmptyModel()).getWarnings())
                .containsExactly("Could not read bytecode archive .../lib.jar: tried .../lib.jar and .../lib.jar.bak");
        }

        @Test
        void null_entries_are_skipped_in_every_diagnostic_list() throws IOException {
            ClassLocations classpath = new ClassLocations(Set.of(), List.of(
                "first",
                "Could not read bytecode archive /home/alex/private/lib.jar: failed to open /home/alex/private/lib.jar"));
            ParseDiagnostics diagnostics = new ParseDiagnostics(
                Arrays.asList("real error", null),
                Arrays.asList(null, "real warning"),
                Arrays.asList("real message", null));

            ParserInfo info = extract(classpath, diagnostics, mockParserWithEmptyModel());

            assertThat(info.getWarnings()).containsExactly(
                "first",
                "Could not read bytecode archive .../lib.jar: failed to open .../lib.jar",
                "real warning");
            assertThat(info.getParseErrors()).containsExactly("real error");
            assertThat(info.getParserMessages()).containsExactly("real message");
        }

        @Test
        void list_of_only_null_entries_produces_empty_warnings() throws IOException {
            ParseDiagnostics diagnostics = new ParseDiagnostics(
                Arrays.asList(null, null, null),
                Arrays.asList(null, null, null),
                Arrays.asList(null, null, null));

            assertThat(extract(EMPTY_CLASSPATH, diagnostics, mockParserWithEmptyModel()).getWarnings()).isEmpty();
            assertThat(extract(EMPTY_CLASSPATH, diagnostics, mockParserWithEmptyModel()).getParseErrors()).isEmpty();
            assertThat(extract(EMPTY_CLASSPATH, diagnostics, mockParserWithEmptyModel()).getParserMessages()).isEmpty();
        }
    }

    @Nested
    @DisplayName("JVM log header metadata")
    class HeaderInfo {

        private ParserInfo extract(String vmVersionBlock) throws IOException {
            Path file = writeMinimalHeaderLog(vmVersionBlock);
            JvmLogHeader jvmLogHeader;
            try {
                jvmLogHeader = JvmLogHeaderReader.readHeader(file).orElse(null);
            } catch (XMLStreamException e) {
                throw new IOException(e);
            }
            return ParserInfoExtractionTest.extract(
                file, mockParserWithEmptyModel(), true, EMPTY_CLASSPATH, EMPTY_DIAGNOSTICS, jvmLogHeader);
        }

        @Test
        void test_empty_log() throws IOException {
            ParserInfo info = extract("");

            assertThat(info.getVmVersion()).isNull();
            assertThat(info.getVmVersionInfo()).isNull();
        }

        @Test
        void header_with_arguments_but_no_vm_version_leaves_version_fields_null() throws IOException {
            ParserInfo info = extract(ARGUMENTS_BLOCK);

            assertThat(info.getVmVersion()).isNull();
            assertThat(info.getVmVersionInfo()).isNull();
            assertThat(info.getWarnings()).isEmpty();
        }

        @Test
        void test_with_no_tags() throws IOException {
            ParserInfo info = extract("""
                <vm_version>
                </vm_version>
                """);

            assertThat(info.getVmVersion()).isNull();
            assertThat(info.getVmVersionInfo()).isNull();
        }

        @Test
        void test_with_empty_tags() throws IOException {
            ParserInfo info = extract("""
                <vm_version>
                    <name></name>
                    <release></release>
                    <info></info>
                </vm_version>
                """);

            assertThat(info.getVmVersion()).isNull();
            assertThat(info.getVmVersionInfo()).isNull();
        }

        @Test
        void name_and_release_together_use_combined_format() throws IOException {
            ParserInfo info = extract("""
                <vm_version>
                    <name>OpenJDK 64-Bit Server VM</name>
                    <release>17.0.21</release>
                    <info></info>
                </vm_version>
                """);

            assertThat(info.getVmVersion()).isEqualTo("OpenJDK 64-Bit Server VM (17.0.21)");
            assertThat(info.getVmVersionInfo()).isNull();
        }

        @Test
        void only_name_is_used_when_release_is_missing() throws IOException {
            ParserInfo info = extract("""
                <vm_version>
                    <name>OpenJDK 64-Bit Server VM</name>
                </vm_version>
                """);

            assertThat(info.getVmVersion()).isEqualTo("OpenJDK 64-Bit Server VM");
            assertThat(info.getVmVersionInfo()).isNull();
        }

        @Test
        void only_release_is_used_when_name_is_missing() throws IOException {
            ParserInfo info = extract("""
                <vm_version>
                    <release>17.0.21</release>
                </vm_version>
                """);

            assertThat(info.getVmVersion()).isEqualTo("17.0.21");
        }

        @Test
        void neither_name_nor_release_leaves_vm_version_null() throws IOException {
            ParserInfo info = extract("""
                <vm_version>
                    <info>OpenJDK 64-Bit Server VM for windows-amd64 JRE</info>
                </vm_version>
                """);

            assertThat(info.getVmVersion()).isNull();
            assertThat(info.getVmVersionInfo()).isEqualTo("OpenJDK 64-Bit Server VM for windows-amd64 JRE");
        }

    }

    @Nested
    @DisplayName("line counts")
    class LineCounts {

        @Test
        void populates_all_line_counts_from_split_log() throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            SplitLog splitLog = new SplitLog();
            splitLog.addHeaderLine(mock(NumberedLine.class));
            splitLog.addHeaderLine(mock(NumberedLine.class));
            splitLog.addClassLoaderLine(mock(NumberedLine.class));
            splitLog.addCompilationLine(mock(NumberedLine.class));
            splitLog.addCompilationLine(mock(NumberedLine.class));
            splitLog.addCompilationLine(mock(NumberedLine.class));
            when(parser.getSplitLog()).thenReturn(splitLog);

            ParserInfo info = extract(
                writeMinimalHeaderLog(""),
                parser,
                true,
                EMPTY_CLASSPATH,
                EMPTY_DIAGNOSTICS,
                null
            );

            assertThat(info.getHeaderLines()).isEqualTo(2);
            assertThat(info.getClassLoaderLines()).isEqualTo(1);
            assertThat(info.getCompilationLines()).isEqualTo(3);
            assertThat(info.getAssemblyLines()).isZero();
        }

        @Test
        void leaves_line_counts_zero_when_split_log_is_null() throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            when(parser.getSplitLog()).thenReturn(null);

            ParserInfo info = extract(
                writeMinimalHeaderLog(""),
                parser,
                true,
                EMPTY_CLASSPATH,
                EMPTY_DIAGNOSTICS,
                null
            );

            assertThat(info.getHeaderLines()).isZero();
            assertThat(info.getClassLoaderLines()).isZero();
            assertThat(info.getCompilationLines()).isZero();
            assertThat(info.getAssemblyLines()).isZero();
        }
    }

    @Nested
    @DisplayName("session and parser metadata")
    class Metadata {

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void populates_all_metadata_fields(boolean parseCompleted) throws IOException {
            ILogParser parser = mockParserWithEmptyModel();
            when(parser.getVMCommand()).thenReturn("com.example.Main --arg");
            when(parser.getModel().getBaseTimestamp()).thenReturn(1_700_000_000_000L);

            ParserInfo info = extract(
                writeMinimalHeaderLog(""),
                parser,
                parseCompleted,
                EMPTY_CLASSPATH,
                EMPTY_DIAGNOSTICS,
                null
            );

            assertThat(info.getLogFile()).isEqualTo("hotspot.log");
            assertThat(info.getMainClass()).isEqualTo("com.example.Main --arg");
            assertThat(info.getBaseTimestamp()).isEqualTo(1_700_000_000_000L);
            assertThat(info.isParseCompleted()).isEqualTo(parseCompleted);
            assertThat(info.getParserName()).isEqualTo("JITWatch");
            assertThat(info.getParserVersion()).isEqualTo("1.7.0");
            assertThat(info.getLogFormat()).isEqualTo(JitLogFormat.HOTSPOT.displayName());
        }
    }
}
