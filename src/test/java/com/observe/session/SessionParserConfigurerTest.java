package com.observe.session;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.parser.LogFormat;
import com.observe.domain.analysis.parser.configuration.ParseConfiguration;
import com.observe.domain.analysis.parser.configuration.SessionParserConfigurer;
import com.observe.exception.SessionParseException;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionParserConfigurerTest {

    @Mock
    private ILogParser parser;

    @Mock
    private JITWatchConfig jitWatchConfig;

    @TempDir
    Path tempDir;

    private Path jdkHome;

    @BeforeEach
    void setUp() throws IOException {
        jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
    }

    @Test
    void resolves_target_classes_automatically() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.classLocations()).containsExactly(classes.toString());
    }

    @Test
    void resolves_src_main_java_automatically() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path sources = Files.createDirectories(project.resolve("src/main/java"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.sourceLocations()).containsExactly(sources.toString());
    }

    @Test
    void warns_when_no_class_locations_found() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w -> assertThat(w).contains("No class locations were found"));
    }

    @Test
    void includes_dump_directories_when_they_exist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        Path lambdaDump = Files.createDirectory(project.resolve("DUMP_LAMBDA_PROXY_CLASS_FILES"));
        Path classDump = Files.createDirectory(project.resolve("DUMP_CLASS_FILES"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.classLocations()).containsExactly(classes.toString(), lambdaDump.toString(), classDump.toString());
    }

    @Test
    void does_not_include_dump_directories_when_they_do_not_exist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectories(project.resolve("target/classes"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.classLocations()).containsExactly(classes.toString());
    }

    @Test
    void includes_jdk_sources_when_src_zip_found() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path lib = Files.createDirectory(jdkHome.resolve("lib"));
        Path sourceArchive = createSourceZip(lib.resolve("src.zip"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.sourceLocations()).containsExactly(sourceArchive.toString());
        assertThat(result.warnings()).noneMatch(w -> w.contains("src.zip"));
    }

    @Test
    void warns_when_jdk_src_zip_not_found() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(w -> assertThat(w).contains("no readable src.zip was found"));
    }

    @Test
    void warns_when_jdk_home_does_not_exist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path missingJdk = tempDir.resolve("missing-jdk");

        ParseConfiguration parseConfiguration = new ParseConfiguration(LogFormat.HOTSPOT, project.toString(), missingJdk.toString());
        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), parseConfiguration);

        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("JDK sources requested")
            .contains("not a readable directory")
            .contains(missingJdk.toString()));
    }

    @Test
    void warns_when_jdk_home_is_not_a_directory() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        Path file = Files.createFile(tempDir.resolve("not-a-dir.txt"));

        ParseConfiguration parseConfiguration = new ParseConfiguration(LogFormat.HOTSPOT, project.toString(), file.toString());
        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), parseConfiguration);

        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("JDK sources requested")
            .contains("not a readable directory"));
    }

    @Test
    void warns_when_jdk_home_has_invalid_path() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));
        String malformed = "jdk" + '\u0000' + "home";

        ParseConfiguration parseConfiguration = new ParseConfiguration(LogFormat.HOTSPOT, project.toString(), malformed);
        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, createLogFile(), parseConfiguration);

        assertThat(result.warnings()).anySatisfy(w -> assertThat(w)
            .contains("JDK sources requested")
            .contains("not a valid path")
            .contains(malformed));
    }

    @Test
    void throws_when_project_directory_does_not_exist() {
        Path missing = tempDir.resolve("missing-project");

        assertThatThrownBy(() -> SessionParserConfigurer.configure(
            parser, createLogFile(), config(missing)))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Project directory is not a readable directory");
    }

    @Test
    void throws_when_configuration_is_null() {
        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, createLogFile(), null))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("configuration");
    }

    @Test
    void throws_when_parser_is_null() throws IOException {
        Path project = Files.createDirectory(tempDir.resolve("project"));

        assertThatThrownBy(() -> SessionParserConfigurer.configure(
            null, createLogFile(), config(project)))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("parser");
    }

    @Test
    void throws_when_log_file_is_null() throws IOException {
        Path project = Files.createDirectory(tempDir.resolve("project"));

        assertThatThrownBy(() -> SessionParserConfigurer.configure(
            parser, null, config(project)))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("logFile");
    }

    @Test
    void two_parse_operations_do_not_share_configuration() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);
        ILogParser secondParser = mock(ILogParser.class);
        JITWatchConfig secondConfig = mock(JITWatchConfig.class);
        when(secondParser.getConfig()).thenReturn(secondConfig);

        Path firstProject = Files.createDirectory(tempDir.resolve("project-first"));
        Path secondProject = Files.createDirectory(tempDir.resolve("project-second"));
        Path firstClasses = Files.createDirectories(firstProject.resolve("target/classes"));
        Path secondClasses = Files.createDirectories(secondProject.resolve("target/classes"));

        SessionParserConfigurer.configure(parser, createLogFile(), config(firstProject));
        SessionParserConfigurer.configure(secondParser, createLogFile(), config(secondProject));

        verify(jitWatchConfig).setClassLocations(List.of(firstClasses.toString()));
        verify(secondConfig).setClassLocations(List.of(secondClasses.toString()));
        verify(jitWatchConfig, never()).setClassLocations(List.of(secondClasses.toString()));
        verify(secondConfig, never()).setClassLocations(List.of(firstClasses.toString()));
    }

    @Test
    void always_updates_parser_config_even_when_locations_are_empty() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path project = Files.createDirectory(tempDir.resolve("project"));

        SessionParserConfigurer.configure(parser, createLogFile(), config(project));

        verify(jitWatchConfig).setClassLocations(List.of());
        verify(jitWatchConfig).setSourceLocations(List.of());
    }

    @Test
    void parsing_configuration_is_not_loaded_from_application_properties() {
        assertThat(getClass().getResourceAsStream("/application.properties"))
            .as("application.properties must not exist on the runtime classpath")
            .isNull();
    }

    private ParseConfiguration config(Path projectDirectory) {
        return new ParseConfiguration(LogFormat.HOTSPOT, projectDirectory.toString(), jdkHome.toString());
    }

    private Path createLogFile() throws IOException {
        return Files.createTempFile(tempDir, "hotspot", ".log");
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