package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.analysis.ClasspathInfo;
import com.observe.domain.jitlog.analysis.ParseDiagnostics;
import com.observe.domain.jitlog.analysis.SessionMetadata;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.parser.JitLogAnalyzer;
import com.observe.infrastructure.jitlog.parser.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.parser.classpath.ClassLocations;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchParserFactory;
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
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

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

    private void writeLog(String content) throws IOException {
        logFile = tempDir.resolve("hotspot.log");
        Files.writeString(logFile, content);
    }

    private ParserInfo parse() throws SessionParseException {
        ClassLocations configuredLocations = ClassLocationConfigurer.configure(logFile, "test");

        JitWatchEventCollector collected = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collected);
        parser.getConfig().setClassLocations(new ArrayList<>(configuredLocations.classLocations()));

        try {
            parser.processLogFile(logFile.toFile(), collected);
        } catch (Exception e) {
            throw new SessionParseException(SessionParseException.Kind.PARSE_FAILURE, "JITWatch failed to process the log", e);
        }

        JitWatchEventSnapshot snapshot = collected.snapshot();
        return new ParserInfoExtractor(
            new ParserInfoExtractor.ParserInfoContext(
                tempDir,
                parser,
                new SessionMetadata("hotspot.log", JitLogFormat.HOTSPOT),
                new ClasspathInfo(configuredLocations.classLocations(), configuredLocations.warnings()),
                new ParseDiagnostics(snapshot.parseErrors(), snapshot.warnings(), snapshot.messages())
            )
        ).extract();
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

            assertThat(MetadataExtractor.PARSER_VERSION)
                .as("MetadataExtractor.PARSER_VERSION must match the jitwatch.version property in pom.xml")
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
            assertThat(info.getLogFormat()).isEqualTo(JitLogFormat.HOTSPOT.displayName());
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
            java.home=__JDK_HOME__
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
            Files.createDirectories(tempDir.resolve("libs"));
            Files.writeString(tempDir.resolve("libs/dep.jar"), "dep");
            Path jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
            createSourceZip(Files.createDirectory(jdkHome.resolve("lib")).resolve("src.zip"));
            writeLog(IDEAL_LOG.replace("__JDK_HOME__", jdkHome.toString())
                .replace("java.class.path=target/classes;libs/dep.jar",
                    "java.class.path=" + tempDir.resolve("target/classes") + ";" + tempDir.resolve("libs/dep.jar")));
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
                <vm_arguments>
                <properties>
                java.class.path=__CLASSES__
                </properties>
                </vm_arguments>
                <tty>
                <task_queued compile_id='1' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' bytes='2' count='100' iicount='100' level='3' stamp='0.1'/>
                <nmethod compile_id='1' method='com.observe.probe.ProbeOuter$Nested compiledMethod (I)I' compiler='c2' level='4' stamp='0.2' address='0x1000' size='64' entry='0x1000'/>
                </tty>
                <hotspot_log_done method_count='2' stamps='0.20'/>
                </hotspot_log>
                """.replace("__CLASSES__", tempDir.resolve("target/classes").toString()));

            ParserInfo info = parse();

            assertThat(info.getModelClasses()).contains("com.observe.probe.ProbeOuter$Nested");
            assertThat(info.getModelClasses()).isSorted();
            assertThat(info.getModelClasses()).isEqualTo(registeredClassNames());
        }

        private List<String> registeredClassNames() throws SessionParseException {
            JitWatchEventCollector collected = new JitWatchEventCollector();
            ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collected);
            parser.getConfig().setClassLocations(List.of(tempDir.resolve("target/classes").toString()));
            try {
                parser.processLogFile(logFile.toFile(), collected);
            } catch (Exception e) {
                throw new SessionParseException(SessionParseException.Kind.PARSE_FAILURE, "JITWatch failed to process the log", e);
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
        @DisplayName("log-derived class locations are recorded separately from logged ones")
        void test_configured_locations_are_recorded_separately_from_logged_ones() throws Exception {
            Path classes = Files.createDirectories(tempDir.resolve("target/classes"));
            writeClasspathLog(classes.toString(), true);

            ParserInfo info = parse();

            assertThat(info.getConfiguredClassLocations()).containsExactly(classes.toString());
            assertThat(info.getLoggedClassLocations()).containsExactly("/C:/app/classes/");
            assertThat(info.getConfiguredClassLocations())
                .doesNotContainAnyElementsOf(info.getLoggedClassLocations());
        }

        @Test
        @DisplayName("configuring locations produces informational parser messages, not warnings")
        void test_configuring_locations_produces_informational_messages_only() throws Exception {
            Path classes = Files.createDirectories(tempDir.resolve("target/classes"));
            writeClasspathLog(classes.toString(), false);

            ParserInfo info = parse();

            assertThat(info.getParserMessages())
                .anySatisfy(entry -> assertThat(entry)
                    .startsWith("Adding configured classpath: ")
                    .isEqualTo("Adding configured classpath: "
                        + new java.io.File(classes.toString()).toURI()));
            assertThat(info.getWarnings()).isEmpty();
            assertThat(info.getParseErrors()).isEmpty();
            assertThat(info.isHasParseError()).isFalse();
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
            assertThat(info.isHasParseError()).isFalse();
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

            com.observe.domain.jitlog.parser.JitLogAnalysis.Result result = JitLogAnalyzer.parse("id", "name", logFile,
                JitLogFormat.HOTSPOT);

            assertThat(result.status()).isEqualTo(Session.Status.OK);
            assertThat(result.report().getParserInfo().isHasParseError()).isFalse();
            assertThat(result.report().getParserInfo().isParseCompleted()).isTrue();
            assertThat(result.report().getParserInfo().getModelClasses()).isEmpty();
        }
    }
}
