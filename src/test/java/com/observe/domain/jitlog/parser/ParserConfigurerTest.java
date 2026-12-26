package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParserConfigurerTest {

    @TempDir
    Path tempDir;
    @Mock
    private ILogParser parser;
    @Mock
    private JITWatchConfig jitWatchConfig;

    @Test
    void resolves_src_main_java_automatically() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path sources = Files.createDirectories(project.resolve("src/main/java"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, emptyLogFile(), config(project), "test");

        assertThat(result.sourceLocations()).containsExactly(sources.toString());
    }

    @Test
    void does_not_include_src_main_java_when_missing() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, emptyLogFile(), config(project), "test");

        assertThat(result.sourceLocations()).isEmpty();
    }

    @Test
    void adds_lambda_proxy_dump_directory_from_log_property_and_warns_when_classpath_missing() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path dump = Files.createDirectories(project.resolve("lambda-proxy-dump"));
        Path logFile = logFileWithProperties(Map.of(LAMBDA_DUMP_PROXY_CLASSES, "lambda-proxy-dump"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).containsExactly(dump.toString());
        assertThat(result.warnings()).singleElement()
            .asString()
            .contains("No class locations were found in the JVM log");
    }

    @Test
    void adds_lambda_proxy_dump_directory_alongside_classpath_without_warnings() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        Path dump = Files.createDirectories(project.resolve("lambda-proxy-dump"));
        Path logFile = logFileWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes",
            LAMBDA_DUMP_PROXY_CLASSES, "lambda-proxy-dump"
        ));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).containsExactly(classes.toString(), dump.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void warns_when_lambda_proxy_dump_directory_is_a_regular_file() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        Files.writeString(project.resolve("not-a-dir.jar"), "file");
        Path logFile = logFileWithProperties(Map.of(
            JAVA_CLASS_PATH, "target/classes",
            LAMBDA_DUMP_PROXY_CLASSES, "not-a-dir.jar"
        ));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).containsExactly(classes.toString());
        assertThat(result.warnings()).singleElement()
            .asString()
            .contains("lambda proxy dump directory")
            .contains("not-a-dir.jar")
            .doesNotContain(project.toString());
    }

    @Test
    void warns_when_lambda_proxy_dump_directory_missing() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path logFile = logFileWithProperties(Map.of(LAMBDA_DUMP_PROXY_CLASSES, "missing-dump"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w -> assertThat(w).contains("missing-dump"));
    }

    @Test
    void resolves_relative_class_locations_from_log_java_class_path() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classesDir = Files.createDirectories(project.resolve("target/classes"));
        Files.createDirectories(project.resolve("libs"));
        Path depJar = Files.writeString(project.resolve("libs/dep.jar"), "dep");

        Path logFile = logFileWithProperties(Map.of(JAVA_CLASS_PATH, "target/classes;libs/dep.jar"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).containsExactly(classesDir.toString(), depJar.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void resolves_colon_separated_classpath_entries() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classesDir = Files.createDirectories(project.resolve("target/classes"));
        Files.createDirectories(project.resolve("libs"));
        Path depJar = Files.writeString(project.resolve("libs/dep.jar"), "dep");

        Path logFile = logFileWithProperties(Map.of(JAVA_CLASS_PATH, "target/classes:libs/dep.jar"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).containsExactly(classesDir.toString(), depJar.toString());
    }

    @Test
    void skips_missing_and_wildcard_classpath_entries_and_warns() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classesDir = Files.createDirectories(project.resolve("target/classes"));

        Path logFile = logFileWithProperties(Map.of(JAVA_CLASS_PATH, "target/classes;libs/*;missing/dep.jar"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).containsExactly(classesDir.toString());
        assertThat(result.warnings())
            .anySatisfy(w -> assertThat(w).contains("libs").contains("*"))
            .anySatisfy(w -> assertThat(w).contains("missing").contains("dep.jar"));
    }

    @Test
    void treats_malformed_log_properties_as_a_warning_and_continues() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path logFile = Files.createTempFile(tempDir, "hotspot", ".log");
        Files.writeString(logFile, """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                    <properties>
                        java.class.path=target/classes
            """, StandardCharsets.UTF_8);

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w ->
            assertThat(w)
                .contains("Could not read JVM log properties")
                .contains("test")
                .doesNotContain(logFile.getFileName().toString()));
        verify(jitWatchConfig).setClassLocations(List.of());
    }

    @Test
    void resolves_relative_java_home_from_log() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path jdkHome = Files.createDirectory(project.resolve("jdk"));
        Path sourceArchive = createSourceZip(Files.createDirectories(jdkHome.resolve("lib")).resolve("src.zip"));

        Path logFile = logFileWithProperties(Map.of(JAVA_HOME, "jdk"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.sourceLocations()).containsExactly(sourceArchive.toString());
    }

    @Test
    void warns_when_no_class_locations_found_in_log() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path logFile = emptyLogFile();

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("No class locations were found in the JVM log")
            .contains("test")
            .doesNotContain(logFile.getFileName().toString()));
    }

    @Test
    void includes_jdk_sources_when_src_zip_found() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
        Path lib = Files.createDirectory(jdkHome.resolve("lib"));
        Path sourceArchive = createSourceZip(lib.resolve("src.zip"));

        Path logFile = logFileWithProperties(Map.of(JAVA_HOME, jdkHome.toString()));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.sourceLocations()).containsExactly(sourceArchive.toString());
        assertThat(result.warnings()).noneMatch(w -> w.contains("src.zip"));
    }

    @Test
    void warns_when_jdk_src_zip_not_found() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path jdkHome = Files.createDirectory(tempDir.resolve("jdk"));

        Path logFile = logFileWithProperties(Map.of(JAVA_HOME, jdkHome.toString()));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("JDK sources requested")
            .contains("no readable src.zip was found")
            .contains(jdkHome.toString()));
    }

    @Test
    void warns_when_jdk_home_from_log_does_not_exist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path missingJdk = tempDir.resolve("missing-jdk");

        Path logFile = logFileWithProperties(Map.of(JAVA_HOME, missingJdk.toString()));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("JDK sources requested")
            .contains("not a readable directory")
            .contains(missingJdk.toString()));
    }

    @Test
    void warns_when_jdk_home_from_log_is_not_a_directory() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path file = Files.createFile(tempDir.resolve("not-a-dir.txt"));

        Path logFile = logFileWithProperties(Map.of(JAVA_HOME, file.toString()));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, logFile, config(project), "test");

        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("JDK sources requested")
            .contains("not a readable directory"));
    }

    @Test
    void does_not_warn_about_jdk_sources_when_log_has_no_java_home_property() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));

        ParserConfigurer.ResolvedLocations result = ParserConfigurer.configure(parser, emptyLogFile(), config(project), "test");

        assertThat(result.warnings()).noneMatch(w -> w.contains("JDK sources requested"));
    }

    @Test
    void throws_when_project_directory_does_not_exist() {
        Path missing = tempDir.resolve("missing-project");

        assertThatThrownBy(() -> ParserConfigurer.configure(parser, emptyLogFile(), config(missing), "test"))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Project directory is not a readable directory");
    }

    @Test
    void throws_when_project_directory_is_a_file_not_a_directory() throws IOException {
        Path file = Files.createFile(tempDir.resolve("not-a-dir.txt"));

        assertThatThrownBy(() -> ParserConfigurer.configure(parser, emptyLogFile(), config(file), "test"))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Project directory is not a readable directory");
    }

    @Test
    void throws_when_project_directory_path_is_invalid() {
        String malformed = "project" + '\u0000' + "dir";

        assertThatThrownBy(() -> ParserConfigurer.configure(
            parser, emptyLogFile(), new ParseConfiguration(JitLogFormat.HOTSPOT, malformed), "test"))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Invalid Project directory")
            .hasMessageContaining(malformed);
    }

    @Test
    void throws_when_configuration_is_null() {
        assertThatThrownBy(() -> ParserConfigurer.configure(parser, emptyLogFile(), null, "test"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("configuration");
    }

    @Test
    void throws_when_parser_is_null() throws IOException {
        Path project = Files.createDirectory(tempDir.resolve("project"));

        assertThatThrownBy(() -> ParserConfigurer.configure(null, emptyLogFile(), config(project), "test"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("parser");
    }

    @Test
    void throws_when_log_file_is_null() throws IOException {
        Path project = Files.createDirectory(tempDir.resolve("project"));

        assertThatThrownBy(() -> ParserConfigurer.configure(parser, null, config(project), "test"))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("logFile");
    }

    @Test
    void relative_project_directory_failure_does_not_expose_working_directory() {
        String relativeMissing = "nonexistent-relative-project-dir";

        assertThatThrownBy(() -> ParserConfigurer.configure(
            parser, emptyLogFile(), new ParseConfiguration(JitLogFormat.HOTSPOT, relativeMissing), "test"))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining(relativeMissing)
            .satisfies(ex -> assertThat(ex.getMessage())
                .doesNotContain(Path.of("").toAbsolutePath().normalize().toString()));
    }

    @Test
    void two_parse_operations_do_not_share_configuration() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);
        ILogParser secondParser = mock(ILogParser.class);
        JITWatchConfig secondConfig = mock(JITWatchConfig.class);
        when(secondParser.getConfig()).thenReturn(secondConfig);

        Path firstProject = Files.createDirectory(tempDir.resolve("project-first"));
        Path secondProject = Files.createDirectory(tempDir.resolve("project-second"));
        Path firstClasses = Files.createDirectories(firstProject.resolve("first/classes"));
        Path secondClasses = Files.createDirectories(secondProject.resolve("second/classes"));

        Path firstLog = logFileWithProperties(Map.of(JAVA_CLASS_PATH, "first/classes"));
        Path secondLog = logFileWithProperties(Map.of(JAVA_CLASS_PATH, "second/classes"));

        ParserConfigurer.configure(parser, firstLog, config(firstProject), "test");
        ParserConfigurer.configure(secondParser, secondLog, config(secondProject), "test");

        verify(jitWatchConfig).setClassLocations(List.of(firstClasses.toString()));
        verify(secondConfig).setClassLocations(List.of(secondClasses.toString()));
        verify(jitWatchConfig, never()).setClassLocations(List.of(secondClasses.toString()));
        verify(secondConfig, never()).setClassLocations(List.of(firstClasses.toString()));
    }

    @Test
    void always_updates_parser_config_even_when_locations_are_empty() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));

        ParserConfigurer.configure(parser, emptyLogFile(), config(project), "test");

        verify(jitWatchConfig).setClassLocations(List.of());
        verify(jitWatchConfig).setSourceLocations(List.of());
    }

    private ParseConfiguration config(Path projectDirectory) {
        return new ParseConfiguration(JitLogFormat.HOTSPOT, projectDirectory.toString());
    }

    private Path emptyLogFile() throws IOException {
        return Files.createTempFile(tempDir, "hotspot", ".log");
    }

    private Path logFileWithProperties(Map<String, String> properties) throws IOException {
        String propertiesXml = properties.entrySet().stream()
            .map(entry -> "    " + entry.getKey() + entry.getValue())
            .collect(Collectors.joining("\n"));

        String xml = """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
                <vm_arguments>
                    <properties>
            %s
                    </properties>
                </vm_arguments>
            </hotspot_log>
            """.formatted(propertiesXml);

        Path logFile = Files.createTempFile(tempDir, "hotspot", ".log");
        Files.writeString(logFile, xml, StandardCharsets.UTF_8);
        return logFile;
    }

    private Path createSourceZip(Path target) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            zip.putNextEntry(new ZipEntry("java/lang/Object.java"));
            zip.write("package java.lang;\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return target;
    }
}