package com.observe.session;

import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.parser.ParseConfiguration;
import com.observe.domain.analysis.parser.SessionParserConfigurer;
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

    @Test
    void shouldUseEmptyLocationsWhenNoLocationsAreConfigured() throws SessionParseException, IOException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();

        // Explicit includeJdkSources=false keeps this independent of the
        // running JVM's java.home (the missing-property default is true).
        ParseConfiguration configuration = config(
            List.of(), List.of(), null, null, false, null);

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).isEmpty();
        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings())
            .singleElement()
            .asString()
            .contains("No class locations were configured");

        verify(parser, times(1)).getConfig();
        verify(jitWatchConfig).setClassLocations(List.of());
        verify(jitWatchConfig).setSourceLocations(List.of());
    }

    @Test
    void shouldResolveConfiguredClassAndSourceLocations() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path projectDirectory = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectory(projectDirectory.resolve("classes"));
        Path sources = Files.createDirectory(projectDirectory.resolve("sources"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(sources.toString()),
            projectDirectory.toString(),
            null,
            false,
            null
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).containsExactly(classes.toString());
        assertThat(result.sourceLocations()).containsExactly(sources.toString());
        assertThat(result.warnings()).isEmpty();

        verify(parser, times(1)).getConfig();
        verify(jitWatchConfig).setClassLocations(List.of(classes.toString()));
        verify(jitWatchConfig).setSourceLocations(List.of(sources.toString()));
    }

    @Test
    void shouldResolveRelativeLocationsAgainstProjectDirectory() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path projectDirectory = Files.createDirectory(tempDir.resolve("project"));
        Path classes = Files.createDirectories(projectDirectory.resolve("target/classes"));
        Path sources = Files.createDirectories(projectDirectory.resolve("src/main/java"));

        ParseConfiguration configuration = config(
            List.of("target/classes"),
            List.of("src/main/java"),
            projectDirectory.toString(),
            null,
            false,
            null
        );

        SessionParserConfigurer.ResolvedLocations result =
            SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).containsExactly(classes.toString());
        assertThat(result.sourceLocations()).containsExactly(sources.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void shouldIncludeDumpDirectoriesWhenTheyExist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path artifactsDirectory = Files.createDirectory(tempDir.resolve("artifacts"));

        Path lambdaDump = Files.createDirectory(artifactsDirectory.resolve("DUMP_LAMBDA_PROXY_CLASS_FILES"));
        Path classDump = Files.createDirectory(artifactsDirectory.resolve("DUMP_CLASS_FILES"));
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            artifactsDirectory.toString(),
            false,
            null
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).containsExactly(classes.toString(), lambdaDump.toString(), classDump.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void shouldNotIncludeDumpDirectoriesWhenTheyDoNotExist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path artifactsDirectory = Files.createDirectory(tempDir.resolve("artifacts"));
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            artifactsDirectory.toString(),
            false,
            null
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).containsExactly(classes.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void shouldIncludeJdkSourcesWhenRequested() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
        Path lib = Files.createDirectory(jdkHome.resolve("lib"));
        Path sourceArchive = lib.resolve("src.zip");
        // A real, valid ZIP archive with one harmless entry, not just an empty
        // file — ZipOutputStream produces a readable archive on close.
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(sourceArchive))) {
            zip.putNextEntry(new ZipEntry("java/lang/Object.java"));
            zip.write("package java.lang;\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        assertThat(Files.size(sourceArchive)).isPositive();

        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            true,
            jdkHome.toString()
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.sourceLocations()).containsExactly(sourceArchive.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void shouldWarnWhenJdkSourcesAreNotFound() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            true,
            jdkHome.toString()
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings()).anySatisfy(warning -> assertThat(warning).contains("no readable src.zip was found"));
    }

    @Test
    void shouldDeduplicateLocations() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString(), classes.toString()),
            List.of(),
            null,
            null,
            false,
            null
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).containsExactly(classes.toString());
    }

    @Test
    void shouldAcceptJarAndZipArchives() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path jar = Files.createFile(tempDir.resolve("application.jar"));
        Path zip = Files.createFile(tempDir.resolve("sources.zip"));

        ParseConfiguration configuration = config(
            List.of(jar.toString()),
            List.of(zip.toString()),
            null,
            null,
            false,
            null
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.classLocations()).containsExactly(jar.toString());
        assertThat(result.sourceLocations()).containsExactly(zip.toString());
    }

    @Test
    void shouldThrowWhenProjectDirectoryDoesNotExist() throws IOException {
        Path logFile = createLogFile();
        Path missingDirectory = tempDir.resolve("missing-project");

        ParseConfiguration configuration = config(
            List.of(),
            List.of(),
            missingDirectory.toString(),
            null,
            false,
            null
        );

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, configuration))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Project directory is not a readable directory");
    }

    @Test
    void shouldThrowWhenArtifactsDirectoryDoesNotExist() throws IOException {
        Path logFile = createLogFile();
        Path missingDirectory = tempDir.resolve("missing-artifacts");

        ParseConfiguration configuration = config(
            List.of(),
            List.of(),
            null,
            missingDirectory.toString(),
            false,
            null
        );

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, configuration))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Artifacts directory is not a readable directory");
    }

    @Test
    void shouldWarnInsteadOfFailingWhenConfiguredJdkHomeDoesNotExist() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path missingJdk = tempDir.resolve("missing-jdk");
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            true,
            missingJdk.toString()
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings())
            .anySatisfy(warning -> assertThat(warning)
                .contains("JDK sources requested")
                .contains("not a readable directory")
                .contains(missingJdk.toString()));
    }

    @Test
    void shouldWarnInsteadOfFailingWhenConfiguredJdkHomeIsNotADirectory() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path invalidJdkHome = Files.createFile(tempDir.resolve("invalid-jdk-home.txt"));
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            true,
            invalidJdkHome.toString()
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings())
            .anySatisfy(warning -> assertThat(warning)
                .contains("JDK sources requested")
                .contains("not a readable directory"));
    }

    @Test
    void shouldWarnInsteadOfFailingWhenConfiguredJdkHomeIsNotAValidPath() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        // A NUL character is illegal in paths on Windows and Unix alike, so
        // Path.of(...) throws InvalidPathException on every OS.
        String malformedJdkHome = "jdk" + '\u0000' + "home";

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            true,
            malformedJdkHome
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.warnings())
            .anySatisfy(warning -> assertThat(warning)
                .contains("JDK sources requested")
                .contains("not a valid path")
                .contains(malformedJdkHome));
    }

    @Test
    void shouldNotInspectJdkHomeWhenJdkSourcesAreNotRequested() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path missingJdk = tempDir.resolve("missing-jdk");
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            false,
            missingJdk.toString()
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        assertThat(result.sourceLocations()).isEmpty();
        assertThat(result.classLocations()).containsExactly(classes.toString());
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void shouldUseRunningJvmHomeWhenJdkHomeIsBlank() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();
        Path classes = Files.createDirectory(tempDir.resolve("classes"));

        ParseConfiguration configuration = config(
            List.of(classes.toString()),
            List.of(),
            null,
            null,
            true,
            null
        );

        SessionParserConfigurer.ResolvedLocations result = SessionParserConfigurer.configure(parser, logFile, configuration);

        // Environment-dependent outcome, both of which are valid: the running
        // JVM's java.home either yields a readable src.zip or a descriptive
        // warning — it must never fail the configuration.
        if (result.sourceLocations().isEmpty()) {
            assertThat(result.warnings()).anySatisfy(
                warning -> assertThat(warning).contains("no readable src.zip was found"));
        } else {
            assertThat(result.sourceLocations()).allSatisfy(
                location -> assertThat(location).endsWith("src.zip"));
        }
    }

    @Test
    void omittedIncludeJdkSourcesDefaultsToTrueAndStaysDistinguishableFromExplicitFalse() {
        assertThat(new ParseConfiguration(null, null, null, null, null, null, null).includeJdkSourcesOrDefault()).isTrue();
        assertThat(new ParseConfiguration(null, null, null, null, null, true, null).includeJdkSourcesOrDefault()).isTrue();
        assertThat(new ParseConfiguration(null, null, null, null, null, false, null).includeJdkSourcesOrDefault()).isFalse();
    }

    @Test
    void parsingConfigurationIsNoLongerLoadedFromApplicationProperties() {
        // The properties file was removed entirely, so nothing on the runtime
        // classpath can act as a hidden global source of parsing configuration.
        // If application.properties is ever restored, this test fails and forces
        // a deliberate decision about what it may contain.
        assertThat(getClass().getResourceAsStream("/application.properties"))
            .as("application.properties must not exist on the runtime classpath")
            .isNull();
    }

    @Test
    void twoParsingOperationsWithDifferentConfigurationsDoNotShareConfiguration() throws IOException, SessionParseException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        ILogParser secondParser = mock(ILogParser.class);
        JITWatchConfig secondConfig = mock(JITWatchConfig.class);
        when(secondParser.getConfig()).thenReturn(secondConfig);

        Path logFile = createLogFile();
        Path firstClasses = Files.createDirectory(tempDir.resolve("classes-first"));
        Path secondClasses = Files.createDirectory(tempDir.resolve("classes-second"));

        ParseConfiguration first = config(List.of(firstClasses.toString()), List.of(), null, null, false, null);
        ParseConfiguration second = config(List.of(secondClasses.toString()), List.of(), null, null, false, null);

        SessionParserConfigurer.ResolvedLocations firstResolved = SessionParserConfigurer.configure(parser, logFile, first);
        SessionParserConfigurer.ResolvedLocations secondResolved = SessionParserConfigurer.configure(secondParser, logFile, second);

        // Each parser received exactly its own request's configuration.
        verify(jitWatchConfig).setClassLocations(List.of(firstClasses.toString()));
        verify(secondConfig).setClassLocations(List.of(secondClasses.toString()));
        verify(jitWatchConfig, never()).setClassLocations(List.of(secondClasses.toString()));
        verify(secondConfig, never()).setClassLocations(List.of(firstClasses.toString()));
        assertThat(firstResolved.classLocations()).containsExactly(firstClasses.toString());
        assertThat(secondResolved.classLocations()).containsExactly(secondClasses.toString());
    }

    @Test
    void shouldThrowWhenClassLocationDoesNotExist() throws IOException {
        Path logFile = createLogFile();
        Path missingClasses = tempDir.resolve("missing-classes");

        ParseConfiguration configuration = config(
            List.of(missingClasses.toString()),
            List.of(),
            null,
            null,
            false,
            null
        );

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, configuration))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Class location is not readable");
    }

    @Test
    void shouldThrowWhenSourceLocationDoesNotExist() throws IOException {
        Path logFile = createLogFile();
        Path missingSources = tempDir.resolve("missing-sources");

        ParseConfiguration configuration = config(
            List.of(),
            List.of(missingSources.toString()),
            null,
            null,
            false,
            null
        );

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, configuration))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Source location is not readable");
    }

    @Test
    void shouldThrowWhenClassLocationIsNotDirectoryOrArchive() throws IOException {
        Path logFile = createLogFile();
        Path invalidFile = Files.createFile(tempDir.resolve("invalid.txt"));

        ParseConfiguration configuration = config(
            List.of(invalidFile.toString()),
            List.of(),
            null,
            null,
            false,
            null
        );

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, configuration))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Class location must be a directory or JAR/ZIP archive");
    }

    @Test
    void shouldThrowWhenSourceLocationIsNotDirectoryOrArchive() throws IOException {
        Path logFile = createLogFile();
        Path invalidFile = Files.createFile(tempDir.resolve("invalid.txt"));

        ParseConfiguration configuration = config(
            List.of(),
            List.of(invalidFile.toString()),
            null,
            null,
            false,
            null
        );

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, configuration))
            .isInstanceOf(SessionParseException.class)
            .hasMessageContaining("Source location must be a directory or JAR/ZIP archive");
    }

    @Test
    void shouldThrowWhenConfigurationIsNull() throws IOException {
        Path logFile = createLogFile();

        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, logFile, null))
            .isInstanceOf(SessionParseException.class)
            .hasMessage("Session analysis configuration is null");
    }

    @Test
    void shouldThrowWhenParserIsNull() throws IOException {
        Path logFile = createLogFile();

        assertThatThrownBy(() -> SessionParserConfigurer.configure(null, logFile, new ParseConfiguration(null, null, null, null, null, null, null)))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("parser");
    }

    @Test
    void shouldThrowWhenLogFileIsNull() {
        assertThatThrownBy(() -> SessionParserConfigurer.configure(parser, null, new ParseConfiguration(null, null, null, null, null, null, null)))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("logFile");
    }

    @Test
    void shouldReplacePreviousParserLocationsWithEmptyLists() throws SessionParseException, IOException {
        when(parser.getConfig()).thenReturn(jitWatchConfig);

        Path logFile = createLogFile();

        // Explicit includeJdkSources=false keeps this independent of the
        // running JVM's java.home (the missing-property default is true).
        ParseConfiguration configuration = config(
            List.of(), List.of(), null, null, false, null);

        SessionParserConfigurer.configure(parser, logFile, configuration);

        verify(jitWatchConfig).setClassLocations(List.of());
        verify(jitWatchConfig).setSourceLocations(List.of());
    }

    /**
     * Test-local factory keeping the argument order of the former
     * AnalysisPropertiesConfiguration.of(...) so existing call sites stay
     * readable: (classLocations, sourceLocations, projectDirectory,
     * artifactsDirectory, includeJdkSources, jdkHome).
     */
    private static ParseConfiguration config(List<String> classLocations, List<String> sourceLocations,
                                             String projectDirectory, String artifactsDirectory,
                                             Boolean includeJdkSources, String jdkHome) {
        return new ParseConfiguration(null, projectDirectory, classLocations, sourceLocations, artifactsDirectory, includeJdkSources, jdkHome);
    }

    private Path createLogFile() throws IOException {
        return Files.createFile(tempDir.resolve("hotspot.log"));
    }
}