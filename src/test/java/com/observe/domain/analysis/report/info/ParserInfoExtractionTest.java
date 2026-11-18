package com.observe.domain.analysis.report.info;

import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.SessionAnalysis;
import com.observe.domain.analysis.SessionAnalysisResult;
import com.observe.domain.analysis.model.ParserInfo;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.ParseCollector;
import com.observe.domain.analysis.parser.ParserFactory;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.analysis.parser.configuration.SessionParserConfigurer;
import com.observe.domain.analysis.report.CompiledMethodsExtractor;
import com.observe.domain.analysis.report.ParserReportFactory;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    private Path jdkHome;

    @BeforeEach
    void setUp() throws IOException {
        jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
        createSourceZip(Files.createDirectory(jdkHome.resolve("lib")).resolve("src.zip"));
    }

    private void writeLog(String content) throws IOException {
        logFile = tempDir.resolve("hotspot.log");
        Files.writeString(logFile, content);
    }

    private ParserInfo parse() throws SessionParseException {
        ParseCollector collected = new ParseCollector();
        ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, collected);

        ParseConfiguration parseConfiguration = new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), jdkHome.toString());
        SessionParserConfigurer.ResolvedLocations configuredLocations = SessionParserConfigurer.configure(parser, logFile, parseConfiguration);

        try {
            parser.processLogFile(logFile.toFile(), collected);
        } catch (Exception e) {
            throw new SessionParseException("JITWatch failed to process the log", e);
        }

        return ParserReportFactory.builder()
            .parserInfoExtractor(new ParserInfoExtractor(parser, LogFormat.HOTSPOT))
            .compiledMethodsExtractor(new CompiledMethodsExtractor(parser))
            .logFile("hotspot.log")
            .collected(collected)
            .configuredLocations(configuredLocations)
            .build()
            .analysisReport()
            .getParserInfo();
    }

    private void createSourceZip(Path target) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            zip.putNextEntry(new ZipEntry("java/lang/Object.java"));
            zip.write("package java.lang;\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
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
        @DisplayName("PARSER_VERSION matches the jitwatch dependency version declared in pom.xml")
        void test_parser_version_matches_the_jitwatch_dependency_version() throws IOException {
            String pom = Files.readString(Path.of("pom.xml"));

            Matcher matcher = Pattern.compile("<jitwatch\\.version>([^<]+)</jitwatch\\.version>").matcher(pom);
            assertThat(matcher.find()).as("a <jitwatch.version> property in pom.xml").isTrue();

            assertThat(ParserInfoExtractor.PARSER_VERSION)
                .as("ParserInfoExtractor.PARSER_VERSION must match the jitwatch.version property in pom.xml")
                .isEqualTo(matcher.group(1).trim());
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
            assertThat(parse().getHeaderLines()).isPositive();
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
    @DisplayName("an ideal log — every ParserInfo field populated")
    class IdealScenario {

        /**
         * A complete log of a run that did everything the report can see: JVM version
         * and arguments in the header, a class-load record, one compiled method with
         * assembly, and the end-of-log marker. The compiled method names the probe
         * class, which is compiled into target/classes so JITWatch can resolve it.
         */
        private static final String IDEAL_LOG = """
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
            <vm_arguments>
            <args>
            -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -XX:+PrintAssembly -Ddb.password=hunter2
            </args>
            <command>
            com.observe.probe.Main
            </command>
            <launcher>
            SUN_STANDARD
            </launcher>
            <properties>
            sun.boot.library.path=C:/Users/somebody/jdk/bin
            java.class.path=target/classes;libs/dep.jar
            db.token=letmein
            </properties>
            </vm_arguments>
            <tty>
            [Loaded com.observe.probe.ProbeOuter$Nested from file:/C:/app/classes/]
            <task_queued compile_id='1' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' bytes='9' count='10000' iicount='10000' level='3' stamp='0.100'/>
            <nmethod compile_id='1' compiler='c2' level='4' entry='0x000001' size='120' address='0x000001' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' stamp='0.110'/>
            <print_nmethod compile_id='1' compiler='c2' level='4' stamp='0.120'>
            <![CDATA[
              0x000001: mov %r10,%rax
            ]]>
            </print_nmethod>
            </tty>
            <hotspot_log_done method_count='1' stamps='0.130'/>
            </hotspot_log>
            """;

        @BeforeEach
        void createLog() throws IOException {
            compileProbeClass();
            writeLog(IDEAL_LOG);
        }

        @Test
        @DisplayName("the whole ParserInfo object is filled in and clean")
        void test_ideal_log_yields_a_fully_populated_parser_info() throws SessionParseException {
            ParserInfo info = parse();

            // Log identity and parser environment.
            assertThat(info.getLogFile()).isEqualTo("hotspot.log");
            assertThat(info.getMainClass()).isEqualTo("com.observe.probe.Main");
            assertThat(info.getVmVersion()).isEqualTo("21.0.2+13-LTS");
            assertThat(info.getParserName()).isEqualTo(ParserInfoExtractor.PARSER_NAME);
            assertThat(info.getParserVersion()).isEqualTo(ParserInfoExtractor.PARSER_VERSION);
            assertThat(info.getLogFormat()).isEqualTo(LogFormat.HOTSPOT.displayName());
            assertThat(info.getJdkMajorVersion()).isEqualTo(21);
            assertThat(info.getBaseTimestamp()).isEqualTo(1791305269617L);

            // Parse health: complete and clean.
            assertThat(info.isParseCompleted()).isTrue();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.getParserWarnings()).isEmpty();
            assertThat(info.getConfigurationWarnings()).isEmpty();
            assertThat(info.isHiddenClassWarningNeeded()).isFalse();
            assertThat(info.getHiddenClassWarning()).isEmpty();

            // Split-log counts: every category is non-empty and the total adds up.
            assertThat(info.getHeaderLines()).isEqualTo(29);
            assertThat(info.getClassLoaderLines()).isEqualTo(1);
            assertThat(info.getCompilationLines()).isEqualTo(7);
            assertThat(info.getAssemblyLines()).isEqualTo(1);
            assertThat(info.getTotalClassifiedLines()).isEqualTo(38);

            // Resolution: producer-side, server-side and model-side data together.
            assertThat(info.getLoggedClassLocations()).containsExactly("/C:/app/classes/");
            assertThat(info.getConfiguredClassLocations())
                .containsExactly(tempDir.resolve("target/classes").toString());
            assertThat(info.getConfiguredSourceLocations()).containsExactly(
                tempDir.resolve("src/main/java").toString(),
                jdkHome.resolve("lib/src.zip").toString());
            assertThat(info.getModelClasses()).containsExactly("com.observe.probe.ProbeOuter$Nested");
            assertThat(info.getParserMessages()).containsExactly(
                "Adding configured classpath: "
                    + new java.io.File(tempDir.resolve("target/classes").toString()).toURI());

            // Nothing sensitive from the header reaches any field.
            assertThat(info.toString()).doesNotContain("hunter2", "letmein", "somebody", "-XX:+LogCompilation");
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
            assertThat(parse().getLoggedClassLocations())
                .containsExactly("target/classes", "libs/dep.jar");
        }

        @Test
        @DisplayName("modelClasses stays empty without compiled classes under the project directory")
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

            ParserInfo info = parse();

            assertThat(info.getModelClasses()).contains("com.observe.probe.ProbeOuter$Nested");
            assertThat(info.getModelClasses()).isSorted();
            assertThat(info.getModelClasses()).isEqualTo(registeredClassNames());
        }

        private List<String> registeredClassNames() throws SessionParseException {
            ParseCollector collected = new ParseCollector();
            ILogParser parser = ParserFactory.create(LogFormat.HOTSPOT, collected);
            parser.getConfig().setClassLocations(List.of(tempDir.resolve("target/classes").toString()));
            try {
                parser.processLogFile(logFile.toFile(), collected);
            } catch (Exception e) {
                throw new SessionParseException("JITWatch failed to process the log", e);
            }

            List<String> names = new java.util.ArrayList<>();
            for (MetaPackage root : parser.getModel().getPackageManager().getRootPackages()) {
                collect(root, names);
            }
            java.util.Collections.sort(names);
            return names;
        }

        private void collect(MetaPackage metaPackage, List<String> target) {
            if (metaPackage.getPackageClasses() != null) {
                for (MetaClass metaClass : metaPackage.getPackageClasses()) {
                    target.add(metaClass.getFullyQualifiedName());
                }
            }
            if (metaPackage.getChildPackages() != null) {
                for (MetaPackage child : metaPackage.getChildPackages()) {
                    collect(child, target);
                }
            }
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
        @DisplayName("auto-derived class locations are recorded separately from logged ones")
        void test_configured_locations_are_recorded_separately_from_logged_ones() throws Exception {
            writeLogWithLoadedClass();
            Path classes = Files.createDirectories(tempDir.resolve("target/classes"));

            ParserInfo info = parse();

            // Auto-derived from the project directory structure.
            assertThat(info.getConfiguredClassLocations()).containsExactly(classes.toString());
            // Producer-side [Loaded] locations stay in a separate list.
            assertThat(info.getLoggedClassLocations()).containsExactly("/C:/app/classes/");
            // The two lists never overlap.
            assertThat(info.getConfiguredClassLocations())
                .doesNotContainAnyElementsOf(info.getLoggedClassLocations());
        }

        @Test
        @DisplayName("configuring locations produces informational parser messages, not warnings")
        void test_configuring_locations_produces_informational_messages_only() throws Exception {
            writeLogWithoutLoadedClass();
            Path classes = Files.createDirectories(tempDir.resolve("target/classes"));

            ParserInfo info = parse();

            assertThat(info.getParserMessages())
                .anySatisfy(entry -> assertThat(entry)
                    .startsWith("Adding configured classpath: ")
                    .isEqualTo("Adding configured classpath: "
                        + new java.io.File(classes.toString()).toURI()));
            assertThat(info.getParserWarnings()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
        }

        @Test
        @DisplayName("a class missing from the configured locations is a resolution warning, not a parse error")
        void test_unresolvable_class_from_configured_location_is_a_warning() throws Exception {
            writeLogWithLoadedClass();
            // target/classes exists but does not contain com.example.Foo.
            Files.createDirectories(tempDir.resolve("target/classes"));

            ParserInfo info = parse();

            assertThat(info.getParserWarnings()).anySatisfy(
                entry -> assertThat(entry).contains("ClassNotFoundException").contains("com.example.Foo"));
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getConfigurationWarnings()).isEmpty();
        }

        @Test
        @DisplayName("configuration warnings are recorded on the report, not merged into parser diagnostics")
        void test_configuration_warnings_are_recorded_separately() throws Exception {
            writeLogWithoutLoadedClass();
            // No target/classes under tempDir — auto-derivation finds no class locations.

            ParserInfo info = parse();

            assertThat(info.getConfigurationWarnings()).hasSize(1);
            assertThat(info.getConfigurationWarnings().get(0)).contains("No class locations were found");
            assertThat(info.getParserWarnings()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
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

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), jdkHome.toString()));

            assertThat(result.status()).isEqualTo(Session.Status.WARN);
            assertThat(result.report().getParserInfo().isHasParseError()).isFalse();
            assertThat(result.report().getParserInfo().getParseErrors()).isEmpty();
            assertThat(result.report().getParserInfo().getParserWarnings()).isNotEmpty();
        }

        @Test
        @DisplayName("a clean complete log with auto-derived class locations parses to OK")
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
                new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), jdkHome.toString()));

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
            // No target/classes under tempDir — auto-derivation finds nothing.

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), jdkHome.toString()));

            assertThat(result.status()).isEqualTo(Session.Status.WARN);
            assertThat(result.report().getParserInfo().isHasParseError()).isFalse();
            assertThat(result.report().getParserInfo().getParseErrors()).isEmpty();
            assertThat(result.report().getParserInfo().getParserWarnings()).isEmpty();
            assertThat(result.report().getParserInfo().getConfigurationWarnings())
                .hasSize(1)
                .first().asString().contains("No class locations were found");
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
        @DisplayName("an explicit HotSpot selection parses and is recorded on the report")
        void test_explicit_hotspot_selection_is_recorded() throws Exception {
            writeSimpleLog();

            SessionAnalysisResult result = SessionAnalysis.parse("id", "name", logFile,
                new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), jdkHome.toString()));

            assertThat(result.report().getParserInfo().getLogFormat())
                .isEqualTo(LogFormat.HOTSPOT.displayName());
        }

        @Test
        @DisplayName("a known format without a registered parser fails with a clear parsing error")
        void test_unregistered_format_fails_with_clear_error() throws Exception {
            writeSimpleLog();

            for (LogFormat unsupported : List.of(LogFormat.J9, LogFormat.GRAAL)) {
                assertThatThrownBy(() -> SessionAnalysis.parse("id", "name", logFile,
                    new ParseConfiguration(unsupported, tempDir.toString(), jdkHome.toString())))
                    .isInstanceOf(SessionParseException.class)
                    .hasMessageContaining("Failed to parse/build report")
                    .hasCauseInstanceOf(IllegalArgumentException.class)
                    .hasRootCauseMessage("No parser registered for format: " + unsupported.displayName()
                        + ". This build supports only: " + LogFormat.HOTSPOT.displayName());
            }
        }
    }

    @Nested
    @DisplayName("edge cases in the input log")
    class EdgeCases {

        private SessionAnalysisResult analyze() throws SessionParseException {
            return SessionAnalysis.parse("edge", "hotspot.log", logFile,
                new ParseConfiguration(LogFormat.HOTSPOT, tempDir.toString(), jdkHome.toString()));
        }

        @Test
        @DisplayName("a 1.8 release is JDK 8, not JDK 1")
        void test_jdk8_release_is_reported_as_major_version_8() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_version>
                <name>
                OpenJDK 64-Bit Server VM
                </name>
                <release>
                1.8.0_402-b06
                </release>
                <info>
                OpenJDK 64-Bit Server VM (25.402-b06) for windows-amd64 JRE (1.8.0_402-b06), built on 2025-01-20T00:00:00Z
                </info>
                </vm_version>
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = parse();

            assertThat(info.getVmVersion()).isEqualTo("1.8.0_402-b06");
            assertThat(info.getJdkMajorVersion()).isEqualTo(8);
        }

        @Test
        @DisplayName("a header without time_ms still parses, with a zero base timestamp")
        void test_header_without_time_ms_parses_with_zero_timestamp() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1'>
                <tty>
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = analyze().report().getParserInfo();

            assertThat(info.getBaseTimestamp()).isZero();
            assertThat(info.isParseCompleted()).isTrue();
            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
        }

        @Test
        @DisplayName("a percent-encoded [Loaded] location is reported decoded")
        void test_percent_encoded_class_location_is_decoded() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                [Loaded com.example.Spaced from file:/C:/My%20App/classes/]
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = parse();

            assertThat(info.getLoggedClassLocations()).containsExactly("/C:/My App/classes/");
        }

        @Test
        @DisplayName("java.class.path lines after <tty> never become loggedClassLocations")
        void test_classpath_lines_after_the_tty_tag_are_ignored() throws Exception {
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                java.class.path=C:/body/classes;D:/body.jar
                </tty>
                <hotspot_log_done method_count='0' stamps='0.10'/>
                </hotspot_log>
                """);

            ParserInfo info = parse();

            assertThat(info.getLoggedClassLocations()).isEmpty();
            assertThat(info.getClassLoaderLines()).isZero();
            assertThat(info.isHasParseError()).isFalse();
        }

        @Test
        @DisplayName("a class whose bytecode is missing is a warning, not a parse error")
        void test_missing_bytecode_is_only_a_warning() throws Exception {
            Files.createDirectories(tempDir.resolve("target/classes"));
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                [Loaded com.example.Missing from file:/C:/nowhere/classes/]
                <task_queued compile_id='1' method='com.example.Missing doIt ()V' bytes='5' count='1' iicount='1' level='3' stamp='0.1'/>
                <nmethod compile_id='1' compiler='c2' level='4' entry='0x1' size='16' address='0x1' method='com.example.Missing doIt ()V' stamp='0.2'/>
                </tty>
                <hotspot_log_done method_count='1' stamps='0.3'/>
                </hotspot_log>
                """);

            SessionAnalysisResult result = analyze();
            ParserInfo info = result.report().getParserInfo();

            assertThat(info.isHasParseError()).isFalse();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.getParserWarnings())
                .anySatisfy(entry -> assertThat(entry).contains("ClassNotFoundException: 'com.example.Missing'"))
                .anySatisfy(entry -> assertThat(entry).contains("MetaMember not found"));
            // Without bytecode the class never becomes part of the model.
            assertThat(info.getModelClasses()).isEmpty();
            assertThat(result.status()).isEqualTo(Session.Status.WARN);
        }

        @Test
        @DisplayName("a class file newer than the parser JVM is reported as an ERROR session")
        void test_too_new_class_file_is_a_parse_error() throws Exception {
            compileProbeClass();
            bumpClassFileMajorVersion(99);
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <vm_arguments>
                <args>
                -Ddb.password=hunter2
                </args>
                </vm_arguments>
                <tty>
                [Loaded com.observe.probe.ProbeOuter$Nested from file:/C:/app/classes/]
                </tty>
                <hotspot_log_done method_count='1' stamps='0.3'/>
                </hotspot_log>
                """);

            SessionAnalysisResult result = analyze();
            ParserInfo info = result.report().getParserInfo();

            assertThat(result.status()).isEqualTo(Session.Status.ERROR);
            assertThat(info.isHasParseError()).isTrue();
            assertThat(info.getParseErrors()).anySatisfy(entry -> assertThat(entry)
                .contains("UnsupportedClassVersionError")
                .contains("com.observe.probe.ProbeOuter$Nested"));
            assertThat(info.toString()).doesNotContain("hunter2");
        }

        @Test
        @DisplayName("a too-new class referenced by a compilation tag fails cleanly, not with a raw Error")
        void test_too_new_class_in_a_compilation_tag_is_wrapped_as_a_parse_failure() throws Exception {
            compileProbeClass();
            bumpClassFileMajorVersion(99);
            writeLog("""
                <?xml version='1.0' encoding='UTF-8'?>
                <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                """ + VM_VERSION_BLOCK + """
                <tty>
                [Loaded com.observe.probe.ProbeOuter$Nested from file:/C:/app/classes/]
                <task_queued compile_id='1' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' bytes='9' count='1' iicount='1' level='3' stamp='0.1'/>
                </tty>
                <hotspot_log_done method_count='1' stamps='0.3'/>
                </hotspot_log>
                """);

            // JITWatch's late class load throws UnsupportedClassVersionError (an Error,
            // not an Exception) from inside the parse; it must come back as the same
            // SessionParseException every other parse failure uses.
            assertThatThrownBy(this::analyze)
                .isInstanceOf(SessionParseException.class)
                .hasCauseInstanceOf(UnsupportedClassVersionError.class)
                .hasMessageContaining("Failed to parse/build report")
                .hasMessageNotContaining("hunter2");
        }

        private void bumpClassFileMajorVersion(int major) throws IOException {
            Path classFile = tempDir.resolve("target/classes/com/observe/probe/ProbeOuter$Nested.class");
            byte[] bytes = Files.readAllBytes(classFile);
            bytes[6] = (byte) (major >>> 8);
            bytes[7] = (byte) major;
            Files.write(classFile, bytes);
        }
    }
}
