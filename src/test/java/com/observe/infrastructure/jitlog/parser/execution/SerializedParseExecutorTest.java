package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.core.JITWatchConfig;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.extract.props.classpath.ClassLocationConfigurer;
import com.observe.infrastructure.jitlog.parser.ParsedSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SerializedParseExecutorTest {

    private static final String LOG = """
        <?xml version='1.0' encoding='UTF-8'?>
        <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
        <task_queued compile_id='7' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.100'/>
        <nmethod compile_id='7' compiler='c1' level='3' size='264' entry='0x1' address='0x1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' stamp='0.110'/>
        <hotspot_log_done method_count='1' stamps='0.120'/>
        </hotspot_log>
        """;
    @TempDir
    Path tempDir;

    private static ClassLocationConfigurer.Configured configure(Path log) throws Exception {
        return ClassLocationConfigurer.configureWithHeader(log, "log.xml");
    }

    private static ILogParser failingParser(Throwable failure) throws IOException {
        ILogParser parser = mock(ILogParser.class);
        when(parser.getConfig()).thenReturn(mock(JITWatchConfig.class));
        doThrow(failure).when(parser)
            .processLogFile(any(File.class), any(ILogParseErrorListener.class));
        return parser;
    }

    private static MockedStatic<JitWatchParserFactory> mockFactory(ILogParser parser) {
        MockedStatic<JitWatchParserFactory> factory = mockStatic(JitWatchParserFactory.class);
        factory.when(() -> JitWatchParserFactory.create(eq(JitLogFormat.HOTSPOT), any(IJITListener.class)))
            .thenReturn(parser);
        return factory;
    }

    @Test
    void parses_the_log_and_returns_a_complete_parsed_session() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);
        ClassLocationConfigurer.Configured configured =
            ClassLocationConfigurer.configureWithHeader(log, "log.xml");

        ParsedSession session = SerializedParseExecutor.execute(
            "session-1", JitLogFormat.HOTSPOT, log, "log.xml", configured);

        assertThat(session.sessionId()).isEqualTo("session-1");
        assertThat(session.parseCompleted()).isTrue();
        assertThat(session.logDisplayName()).isEqualTo("log.xml");
        assertThat(session.format()).isEqualTo(JitLogFormat.HOTSPOT);
        assertThat(session.parserOutputs().parser()).isNotNull();
        assertThat(session.parserOutputs().locations()).isSameAs(configured.locations());
        assertThat(session.parserOutputs().jvmLogHeader()).isEqualTo(configured.jvmLogHeader());
        assertThat(session.parserOutputs().eventSnapshot().jitEvents()).hasSize(2);
        assertThat(session.parserOutputs().eventSnapshot().capturedTags()).hasSize(2);
    }

    @Test
    void rejects_unregistered_format_before_parsing() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);
        ClassLocationConfigurer.Configured configured =
            ClassLocationConfigurer.configureWithHeader(log, "log.xml");

        assertThatThrownBy(() -> SerializedParseExecutor.execute(
            "session-1", JitLogFormat.J9, log, "log.xml", configured))
            .isInstanceOfSatisfying(SessionParseException.class, failure ->
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.INVALID_INPUT));
    }

    @Test
    void wraps_parser_io_failure_as_storage_error() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);
        ClassLocationConfigurer.Configured configured = configure(log);
        IOException cause = new IOException("disk failure");
        ILogParser parser = failingParser(cause);

        try (MockedStatic<JitWatchParserFactory> factory = mockFactory(parser)) {
            assertThatThrownBy(() -> SerializedParseExecutor.execute(
                "session-1", JitLogFormat.HOTSPOT, log, "log.xml", configured))
                .isInstanceOfSatisfying(SessionParseException.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.STORAGE_ERROR);
                    assertThat(failure.getMessage())
                        .isEqualTo("Could not read the log file while parsing log.xml");
                    assertThat(failure.getCause()).isSameAs(cause);
                });
        }
    }

    @Test
    void maps_unsupported_class_version_error_to_parse_failure() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);
        ClassLocationConfigurer.Configured configured = configure(log);
        UnsupportedClassVersionError cause = new UnsupportedClassVersionError(
            "t.Impl has been compiled by a more recent version of the Java Runtime");
        ILogParser parser = failingParser(cause);

        try (MockedStatic<JitWatchParserFactory> factory = mockFactory(parser)) {
            assertThatThrownBy(() -> SerializedParseExecutor.execute(
                "session-1", JitLogFormat.HOTSPOT, log, "log.xml", configured))
                .isInstanceOfSatisfying(SessionParseException.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.PARSE_FAILURE);
                    assertThat(failure.getMessage()).isEqualTo(
                        "A class file referenced by log.xml was compiled for a newer Java version than this server runs");
                    assertThat(failure.getCause()).isSameAs(cause);
                });
        }
    }

    @Test
    void maps_parser_runtime_failure_to_parse_failure() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);
        ClassLocationConfigurer.Configured configured = configure(log);
        IllegalStateException cause = new IllegalStateException("boom");
        ILogParser parser = failingParser(cause);

        try (MockedStatic<JitWatchParserFactory> factory = mockFactory(parser)) {
            assertThatThrownBy(() -> SerializedParseExecutor.execute(
                "session-1", JitLogFormat.HOTSPOT, log, "log.xml", configured))
                .isInstanceOfSatisfying(SessionParseException.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.PARSE_FAILURE);
                    assertThat(failure.getMessage()).isEqualTo("JITWatch could not parse log.xml");
                    assertThat(failure.getCause()).isSameAs(cause);
                });
        }
    }
}
