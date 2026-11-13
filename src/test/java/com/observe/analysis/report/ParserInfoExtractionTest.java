package com.observe.analysis.report;

import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.SessionAnalysis;
import com.observe.domain.analysis.SessionAnalysisResult;
import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsExtractor;
import com.observe.domain.analysis.parser.*;
import com.observe.domain.analysis.report.AnalysisReportFactory;
import com.observe.domain.analysis.report.ParserInfoExtractor;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Populates {@link ParserInfo} through the real JITWatch parser on synthetic
 * HotSpot logs, pinning the semantics of the general parser-info contract.
 *
 * <p>The fixtures use the multi-line {@code <name>}/<code>&lt;release&gt;</code>/
 * {@code <info>} shape the JVM actually writes. JITWatch 1.7.0 mis-nests tags
 * that are opened and closed on a single line (e.g. {@code <release>27.0</release>}),
 * which silently disables version detection and end-of-log handling — the
 * fixtures avoid that shape.</p>
 */
@DisplayName("ParserInfo extraction from a parsed log")
class ParserInfoExtractionTest {

    /**
     * Header shaped like a real JDK 27 log, with deliberately sensitive
     * producer-side content in {@code <args>} and {@code <properties>} that
     * must never surface in the report.
     */
    private static final String VM_VERSION_BLOCK = """
        <vm_version>
        <name>
        OpenJDK 64-Bit Server VM
        </name>
        <release>
        27.0.1.0.3+1-2
        </release>
        <info>
        OpenJDK 64-Bit Server VM (27.0.1.0.3+1-2) for windows-amd64 JRE (27.0.1.0.3+1-2), built on 2026-10-24T00:09:05Z
        </info>
        </vm_version>
        """;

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

    private ParserInfo parse() throws SessionParseException {
        return parse(null, null);
    }

    /**
     * @param classLocations server-side class locations to configure for the
     *                       parser, or null for none
     */
    private ParserInfo parse(List<String> classLocations, List<String> sourceLocations) throws SessionParseException {
        ParseCollector collected = new ParseCollector();
        ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, collected);

        SessionParserConfigurer.ResolvedLocations configuredLocations = null;
        if (classLocations != null || sourceLocations != null) {
            ParseConfiguration configuration = new ParseConfiguration(
                null,
                tempDir.toString(),
                classLocations == null ? List.of() : classLocations,
                sourceLocations == null ? List.of() : sourceLocations,
                null,
                false,
                null
            );
            configuredLocations = SessionParserConfigurer.configure(parser, logFile, configuration);
        }

        try {
            parser.processLogFile(logFile.toFile(), collected);
        } catch (Exception e) {
            throw new SessionParseException("JITWatch failed to process the log", e);
        }

        AnalysisReportFactory reportFactory = AnalysisReportFactory.builder()
            .parserInfoExtractor(new ParserInfoExtractor(parser, LogFormat.HOTSPOT))
            .compiledMethodsExtractor(new CompiledMethodsExtractor(parser))
            .logFile("hotspot.log")
            .collected(collected)
            .configuredLocations(configuredLocations)
            .build();

        AnalysisReport report = reportFactory.analysisReport();
        return report.getParserInfo();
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
        @DisplayName("vmVersion comes from <vm_version><release>")
        void test_vm_version_is_extracted_from_the_release_element() throws SessionParseException {
            assertThat(parse().getVmVersion()).isEqualTo("27.0.1.0.3+1-2");
        }

        @Test
        @DisplayName("a log with <hotspot_log_done> is parse-completed and clean")
        void test_completed_log_is_parse_completed_and_not_an_error() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.isParseCompleted()).isTrue();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
        }

        @Test
        @DisplayName("JDK version, base timestamp and parser environment are recorded")
        void test_jvm_and_parser_environment_metadata() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getJdkMajorVersion()).isEqualTo(27);
            assertThat(info.getBaseTimestamp()).isEqualTo(1791305269617L);
            assertThat(info.getParserName()).isEqualTo("JITWatch");
            assertThat(info.getParserVersion()).isEqualTo("1.7.0");
            assertThat(info.getLogFormat()).isEqualTo(LogFormat.HOTSPOT.displayName());
        }

        @Test
        @DisplayName("loggedClassLocations come from [Loaded] lines; the java.class.path fallback is skipped")
        void test_parsed_classloader_locations_win_over_the_header_fallback() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getLoggedClassLocations()).containsExactly("/C:/app/classes/");
            assertThat(info.getClassLoaderLines()).isEqualTo(1);
        }

        @Test
        @DisplayName("headerLines is counted, but no raw header content is in the report")
        void test_header_is_counted_but_not_retained() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getHeaderLines()).isPositive();
        }

        @Test
        @DisplayName("a class only named in a [Loaded] line is not registered in the model")
        void test_classpath_entry_is_not_a_registered_model_class() throws SessionParseException {
            assertThat(parse().getModelClasses()).doesNotContain("com.example.Foo");
        }

        @Test
        @DisplayName("no sensitive producer-side values reach the report")
        void test_sensitive_header_values_are_absent() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getMainClass()).doesNotContain("hunter2").doesNotContain("letmein");
            assertThat(info.getVmVersion()).doesNotContain("hunter2").doesNotContain("letmein");
            assertThat(info.getParseErrors()).allSatisfy(
                entry -> assertThat(entry).doesNotContain("hunter2").doesNotContain("letmein"));
            assertThat(info.getParserWarnings()).allSatisfy(
                entry -> assertThat(entry).doesNotContain("hunter2").doesNotContain("letmein"));
            assertThat(info.getParserMessages()).allSatisfy(
                entry -> assertThat(entry).doesNotContain("hunter2").doesNotContain("letmein"));
        }
    }

    @Nested
    @DisplayName("a truncated log without <hotspot_log_done>")
    class TruncatedLog {

        @BeforeEach
        void createLog() throws IOException {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                <task_queued compile_id='1' method='com.example.Foo run ()V' bytes='2' count='1' iicount='1' level='3' stamp='0.1'/>
                """);
        }

        @Test
        @DisplayName("parseCompleted is false while the parse itself is clean")
        void test_truncated_log_is_incomplete_but_not_an_error() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.isParseCompleted()).isFalse();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
            // An unresolvable member in the truncated tail surfaces as a
            // parser WARNING (SessionAnalysis maps those to WARN, never to
            // ERROR); the message text carries no artificial prefix.
            assertThat(info.getParserWarnings()).hasSize(1);
            assertThat(info.getParserWarnings().get(0)).contains("com.example.Foo");
            assertThat(info.getParserWarnings().get(0)).doesNotStartWith("ERR:");
        }

        @Test
        @DisplayName("everything parsed before the truncation is still reported")
        void test_content_before_the_truncation_is_still_reported() throws SessionParseException {
            ParserInfo info = parse();

            assertThat(info.getJdkMajorVersion()).isEqualTo(27);
            assertThat(info.getVmVersion()).isEqualTo("27.0.1.0.3+1-2");
            assertThat(info.getCompilationLines()).isEqualTo(1);
            assertThat(info.getLogFile()).isEqualTo("hotspot.log");
        }
    }

    @Nested
    @DisplayName("a log without [Loaded] lines")
    class HeaderClasspathFallback {

        @BeforeEach
        void createLog() throws IOException {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + ARGUMENTS_BLOCK + """
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);
        }

        @Test
        @DisplayName("loggedClassLocations fall back to java.class.path, deduplicated and normalized")
        void test_header_classpath_fallback_deduplicates_and_normalizes() throws SessionParseException {
            ParserInfo info = parse();

            // Order is the java.class.path source order: the duplicate
            // 'target/classes' is dropped keeping its first occurrence and '.'
            // is dropped, while 'libs/dep.jar' stays in the position the
            // producer declared it — classpath order can matter for resolution.
            assertThat(info.getLoggedClassLocations())
                .containsExactly("target/classes", "libs/dep.jar");
        }

        @Test
        @DisplayName("modelClasses stays empty without configured class locations")
        void test_no_model_classes_without_class_locations() throws SessionParseException {
            assertThat(parse().getModelClasses()).isEmpty();
        }
    }

    @Nested
    @DisplayName("parsed classpath ordering")
    class ParsedClasspathOrdering {

        @Test
        @DisplayName("[Loaded] locations are deduplicated and returned alphabetically sorted by JITWatch")
        void test_parsed_locations_are_deduplicated_and_sorted_by_jitwatch() throws IOException, SessionParseException {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                [Loaded com.example.Zebra from file:/C:/app/lib/b.jar]
                [Loaded com.example.Alpha from file:/C:/app/lib/a.jar]
                [Loaded com.example.Dupe from file:/C:/app/lib/b.jar]
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            // Encounter order would be b.jar, a.jar, b.jar. JITWatch collects
            // parsed locations in a set and returns them alphabetically sorted,
            // so the report shows the deduplicated, sorted order instead.
            assertThat(parse().getLoggedClassLocations())
                .containsExactly("/C:/app/lib/a.jar", "/C:/app/lib/b.jar");
        }
    }

    @Nested
    @DisplayName("model classes")
    class ModelClasses {

        @Test
        @DisplayName("modelClasses are exactly the classes registered in the PackageManager")
        void test_model_classes_match_the_registered_package_manager_classes() throws Exception {
            compileProbeClass();
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                <task_queued compile_id='1' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' bytes='2' count='100' iicount='100' level='3' stamp='0.1'/>
                <nmethod compile_id='1' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' compiler='c2' level='4' stamp='0.2' address='0x1000' size='64' entry='0x1000'/>
                </tty>
                <hotspot_log_done method_count='2' stamps='0.20'/>
                </hotspot_log>
                """);

            List<String> classLocations = List.of(tempDir.resolve("target/classes").toString());
            ParserInfo info = parse(classLocations, List.of());

            assertThat(info.getModelClasses()).contains("com.observe.probe.ProbeOuter$Nested");
            assertThat(info.getModelClasses()).isSorted();
            assertThat(info.getModelClasses()).isEqualTo(registeredClassNames(info));
        }

        /**
         * Walks the PackageManager the same way the extractor does, independently
         * of ParserInfo, so the field is pinned to "classes registered in the
         * model" — not "classes with bytecode" and not "classpath entries".
         */
        private List<String> registeredClassNames(ParserInfo info) throws SessionParseException {
            ParseCollector collected = new ParseCollector();
            ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, collected);
            parser.getConfig().setClassLocations(List.of(tempDir.resolve("target/classes").toString()));
            try {
                parser.processLogFile(logFile.toFile(), collected);
            } catch (Exception e) {
                throw new SessionParseException("JITWatch failed to process the log", e);
            }

            List<String> names = new java.util.ArrayList<>();
            for (com.chrisnewland.jitwatch.model.MetaPackage root : parser.getModel().getPackageManager().getRootPackages()) {
                collect(root, names);
            }
            java.util.Collections.sort(names);
            return names;
        }

        private void collect(com.chrisnewland.jitwatch.model.MetaPackage metaPackage, List<String> target) {
            if (metaPackage.getPackageClasses() != null) {
                for (com.chrisnewland.jitwatch.model.MetaClass metaClass : metaPackage.getPackageClasses()) {
                    target.add(metaClass.getFullyQualifiedName());
                }
            }
            if (metaPackage.getChildPackages() != null) {
                for (com.chrisnewland.jitwatch.model.MetaPackage child : metaPackage.getChildPackages()) {
                    collect(child, target);
                }
            }
        }

        private void compileProbeClass() throws IOException {
            Path sources = Files.createDirectories(tempDir.resolve("src/main/java/com/observe/probe"));
            Path classes = Files.createDirectories(tempDir.resolve("target/classes"));
            Path sourceFile = sources.resolve("ProbeOuter.java");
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
            assertThat(compiler).as("Tests must run on a JDK so they can compile an isolated probe class").isNotNull();
            assertThat(compiler.run(null, null, null, "-d", classes.toString(), sourceFile.toString())).isZero();
        }
    }

    @Nested
    @DisplayName("configured locations")
    class ConfiguredLocations {

        private void writeLogWithLoadedClass() throws IOException {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                [Loaded com.example.Foo from file:/C:/app/classes/]
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);
        }

        private void writeLogWithoutLoadedClass() throws IOException {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);
        }

        @Test
        @DisplayName("configured class and source locations are recorded separately from logged ones")
        void test_configured_locations_are_recorded_separately_from_logged_ones() throws Exception {
            writeLogWithLoadedClass();
            Path classes = Files.createDirectories(tempDir.resolve("app-classes"));
            Path sources = Files.createFile(tempDir.resolve("src.zip"));

            ParserInfo info = parse(List.of(classes.toString()), List.of(sources.toString()));

            // Server-side configuration, exactly as the configurer resolved it.
            assertThat(info.getConfiguredClassLocations()).containsExactly(classes.toString());
            assertThat(info.getConfiguredSourceLocations()).containsExactly(sources.toString());
            // Producer-side locations from the log stay a separate list.
            assertThat(info.getLoggedClassLocations()).containsExactly("/C:/app/classes/");
        }

        @Test
        @DisplayName("configuring locations produces informational parser messages, not warnings")
        void test_configuring_locations_produces_informational_messages_only() throws Exception {
            writeLogWithoutLoadedClass();
            Path classes = Files.createDirectories(tempDir.resolve("app-classes"));

            ParserInfo info = parse(List.of(classes.toString()), List.of());

            // 'Adding configured classpath: ...' is INFO: it reaches the parser
            // through the informational channel and is never a problem.
            // JITWatch logs File#toURI, whose form is 'file:/...' (one slash).
            assertThat(info.getParserMessages())
                .anySatisfy(entry -> assertThat(entry)
                    .startsWith("Adding configured classpath: ")
                    .isEqualTo("Adding configured classpath: "
                        + new java.io.File(classes.toString()).toURI().toString()));
            assertThat(info.getParserWarnings()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
        }

        @Test
        @DisplayName("a class missing from the configured locations is a resolution warning, not a parse error")
        void test_unresolvable_class_from_configured_location_is_a_warning() throws Exception {
            writeLogWithLoadedClass();
            Path classes = Files.createDirectories(tempDir.resolve("app-classes"));

            ParserInfo info = parse(List.of(classes.toString()), List.of());

            // JITWatch tries to resolve com.example.Foo from the configured
            // location, fails, and logs a ClassNotFoundException through its
            // non-fatal channel. Parsing itself stayed clean.
            assertThat(info.getParserWarnings()).anySatisfy(
                entry -> assertThat(entry).contains("ClassNotFoundException").contains("com.example.Foo"));
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
            // JITWatch diagnostics and configuration warnings keep separate lists.
            assertThat(info.getConfigurationWarnings()).isEmpty();
        }

        @Test
        @DisplayName("configuration warnings are recorded on the report, not merged into parser diagnostics")
        void test_configuration_warnings_are_recorded_separately() throws Exception {
            writeLogWithoutLoadedClass();

            // An empty class-location configuration triggers the configurer's
            // "No class locations were configured..." warning.
            ParserInfo info = parse(List.of(), List.of());

            assertThat(info.getConfigurationWarnings()).hasSize(1);
            assertThat(info.getConfigurationWarnings().get(0)).contains("No class locations were configured");
            // The same information appears exactly once: no duplication into
            // the JITWatch channels and no second copy elsewhere.
            assertThat(info.getParserWarnings()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
        }

        @Test
        @DisplayName("without configuration the configured location lists are empty")
        void test_no_configuration_yields_empty_configured_lists() throws Exception {
            writeLogWithoutLoadedClass();

            ParserInfo info = parse();

            assertThat(info.getConfiguredClassLocations()).isEmpty();
            assertThat(info.getConfiguredSourceLocations()).isEmpty();
            assertThat(info.getConfigurationWarnings()).isEmpty();
        }
    }

    @Nested
    @DisplayName("classified-line statistics")
    class Statistics {

        @Test
        @DisplayName("compilationLines counts every post-header tag line, not only compilation tags")
        void test_compilation_lines_count_every_tag_line() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                [Loaded com.example.Foo from file:/C:/app/classes/]
                <task_queued compile_id='1' method='com.example.Foo run ()V' bytes='2' count='1' iicount='1' level='3' stamp='0.1'/>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = parse();

            // Only ONE line is compilation-related (<task_queued>); the closing
            // </tty>, <hotspot_log_done/> and </hotspot_log> are plain tag lines.
            assertThat(info.getCompilationLines()).isEqualTo(4);
            assertThat(info.getClassLoaderLines()).isEqualTo(1);
            assertThat(info.getAssemblyLines()).isZero();
            assertThat(info.getHeaderLines()).isPositive();
        }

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

        @Test
        @DisplayName("an empty log parses with zero statistics and no error")
        void test_empty_log_yields_zero_statistics_and_no_error() throws Exception {
            writeLog("");

            ParserInfo info = parse();

            assertThat(info.getHeaderLines()).isZero();
            assertThat(info.getClassLoaderLines()).isZero();
            assertThat(info.getCompilationLines()).isZero();
            assertThat(info.getAssemblyLines()).isZero();
            assertThat(info.getTotalClassifiedLines()).isZero();
            assertThat(info.getLoggedClassLocations()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
        }
    }

    @Nested
    @DisplayName("session status interplay")
    class SessionStatus {

        @Test
        @DisplayName("a completed log with only benign warnings still parses to OK/WARN, not ERROR")
        void test_completed_log_has_no_error_entries() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = parse();

            // ERROR would require hasParseError or parseErrors; neither is set.
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
        }

        @Test
        @DisplayName("a truncated log whose tail member cannot be resolved is WARN, never ERROR")
        void test_parser_warnings_map_to_warn_not_error() throws Exception {
            Files.createDirectories(tempDir.resolve("target/classes"));
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                <task_queued compile_id='1' method='com.example.Foo run ()V' bytes='2' count='1' iicount='1' level='3' stamp='0.1'/>
                """);

            // A configured (empty) class location keeps configuration warnings
            // out of the way, so the WARN can only come from the parser's
            // non-fatal diagnostic about the unresolvable tail member.
            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(null, tempDir.toString(),
                    List.of(tempDir.resolve("target/classes").toString()), null, null, false, null));

            assertThat(result.status()).isEqualTo(Session.Status.WARN);
            assertThat(result.report().getParserInfo().isHasParseError()).isFalse();
            assertThat(result.report().getParserInfo().getParseErrors()).isEmpty();
            assertThat(result.report().getParserInfo().getParserWarnings()).isNotEmpty();
        }

        @Test
        @DisplayName("a clean complete log with a configured class location parses to OK")
        void test_clean_complete_log_is_ok_with_configuration() throws Exception {
            Files.createDirectories(tempDir.resolve("target/classes"));
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(null, tempDir.toString(),
                    List.of(tempDir.resolve("target/classes").toString()), null, null, false, null));

            // A clean, complete parse is healthy even though analysis resolved
            // nothing: the log registers no classes here.
            assertThat(result.status()).isEqualTo(Session.Status.OK);
            assertThat(result.report().getParserInfo().isHasParseError()).isFalse();
            assertThat(result.report().getParserInfo().isParseCompleted()).isTrue();
            assertThat(result.report().getParserInfo().getModelClasses()).isEmpty();
        }

        @Test
        @DisplayName("missing class locations warn at session level but are not a parse failure")
        void test_missing_configuration_warns_without_parse_error() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(null, tempDir.toString(), null, null, null, false, null));

            assertThat(result.status()).isEqualTo(Session.Status.WARN);
            // The warning is about missing configuration, not the parse: every
            // JITWatch diagnostic channel stays clean, and the report carries
            // exactly the configuration warning that drove the WARN status.
            assertThat(result.report().getParserInfo().isHasParseError()).isFalse();
            assertThat(result.report().getParserInfo().getParseErrors()).isEmpty();
            assertThat(result.report().getParserInfo().getParserWarnings()).isEmpty();
            assertThat(result.report().getParserInfo().getConfigurationWarnings())
                .hasSize(1)
                .first().asString().contains("No class locations were configured");
            assertThat(result.report().getParserInfo().getConfiguredClassLocations()).isEmpty();
        }
    }

    @Nested
    @DisplayName("log format selection")
    class LogFormatSelection {

        private static final String SIMPLE_LOG = """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_version>
            <name>
            OpenJDK 64-Bit Server VM
            </name>
            <release>
            27.0.1.0.3+1-2
            </release>
            </vm_version>
            <tty>
            </tty>
            <hotspot_log_done method_count='0' stamps='0.10'/>
            </hotspot_log>
            """;

        private void writeSimpleLog() throws IOException {
            writeLog(SIMPLE_LOG);
        }

        @Test
        @DisplayName("an omitted logFormat defaults to HotSpot LogCompilation")
        void test_omitted_log_format_defaults_to_hotspot() throws Exception {
            writeSimpleLog();

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(null, null, null, null, null, null, null));

            assertThat(result.report().getParserInfo().getLogFormat())
                .isEqualTo(LogFormat.HOTSPOT.displayName());
        }

        @Test
        @DisplayName("an explicit HotSpot selection parses and is recorded on the report")
        void test_explicit_hotspot_selection_is_recorded() throws Exception {
            writeSimpleLog();

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(LogFormat.HOTSPOT, null, null, null, null, null, null));

            assertThat(result.report().getParserInfo().getLogFormat())
                .isEqualTo(LogFormat.HOTSPOT.displayName());
        }

        @Test
        @DisplayName("a known format without a registered parser fails with a clear parsing error")
        void test_unregistered_format_fails_with_clear_error() throws Exception {
            writeSimpleLog();

            for (LogFormat unsupported : List.of(LogFormat.J9, LogFormat.GRAAL)) {
                assertThatThrownBy(() -> SessionAnalysis.parse("id", "name", logFile,
                    new ParseConfiguration(unsupported, null, null, null, null, null, null)))
                    .isInstanceOf(SessionParseException.class)
                    .hasMessageContaining("Failed to parse/build report")
                    .hasCauseInstanceOf(IllegalArgumentException.class)
                    .hasRootCauseMessage("No parser registered for format: " + unsupported.displayName()
                        + ". This build supports only: " + LogFormat.HOTSPOT.displayName());
            }
        }

        @Test
        @DisplayName("ParserFactory rejects a null format outright")
        void test_null_format_is_rejected() {
            assertThatThrownBy(() -> ParserFactory.create((LogFormat) null, new ParseCollector()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("format is null");
        }
    }
}
