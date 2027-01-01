package com.observe.infrastructure.jitlog.parser;

import com.observe.domain.jitlog.CompilationTimelineEvent;
import com.observe.domain.jitlog.JitLogFormat;
import com.observe.domain.jitlog.JitLogParser;
import com.observe.exception.SessionParseException;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.observe.domain.jitlog.CompilationTimelineEvent.Type.QUEUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JitLogAnalyzerTest {

    @TempDir
    private Path directory;

    private Locale previousLocale;

    @BeforeEach
    void useStableDecimalLocale() {
        previousLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @AfterEach
    void restoreDecimalLocale() {
        Locale.setDefault(previousLocale);
    }

    @Test
    void preserves_exact_tag_metadata_when_events_share_a_millisecond() throws Exception {
        String fixture;

        try (InputStream input = Objects.requireNonNull(getClass().getResourceAsStream("/hotspot-stale-compilation.log"))) {
            fixture = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }

        Path log = directory.resolve("log.xml");
        Files.writeString(log, fixture.replace("stamp='0.100'", "stamp='0.1001'")
            .replace("stamp='0.120'", "stamp='0.1009'"));

        JitLogParser.Result result = JitLogAnalyzer.analyze("test", "log.xml", log, JitLogFormat.HOTSPOT);

        List<CompilationTimelineEvent> queues = result.report().getCompilationTimeline().stream()
            .filter(event -> event.getType() == QUEUE).toList();
        assertThat(queues).extracting(CompilationTimelineEvent::getCompileId).containsExactly("1", "2", "3");
        assertThat(queues.get(0).getTimestampMillis()).isCloseTo(100.1, org.assertj.core.data.Offset.offset(0.00001));
        assertThat(queues.get(1).getTimestampMillis()).isCloseTo(100.9, org.assertj.core.data.Offset.offset(0.00001));
    }

    @Test
    void missing_upload_is_a_storage_failure() {
        Path missing = directory.resolve("private-upload.xml");

        assertThatThrownBy(() -> JitLogAnalyzer.analyze("test", "upload.xml", missing,
            JitLogFormat.HOTSPOT))
            .isInstanceOfSatisfying(SessionParseException.class, failure -> {
                assertThat(failure.kind()).isEqualTo(SessionParseException.Kind.STORAGE_ERROR);
                assertThat(failure.getMessage()).doesNotContain(directory.toString());
            });
    }

    @Test
    void rejects_null_and_blank_inputs() {
        Path log = directory.resolve("log.xml");

        assertThatThrownBy(() -> JitLogAnalyzer.analyze(null, "log.xml", log, JitLogFormat.HOTSPOT))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> JitLogAnalyzer.analyze(" ", "log.xml", log, JitLogFormat.HOTSPOT))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> JitLogAnalyzer.analyze("test", null, log, JitLogFormat.HOTSPOT))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> JitLogAnalyzer.analyze("test", "log.xml", null, JitLogFormat.HOTSPOT))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> JitLogAnalyzer.analyze("test", "log.xml", log, null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void returns_class_locations_resolved_from_the_log_and_analyzes_it() throws Exception {
        Path classes = Files.createDirectories(directory.resolve("app-classes"));
        Path log = directory.resolve("with-classpath.log");
        Files.writeString(log, """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <vm_arguments>
            <command>
            com.observe.demo.Test
            </command>
            <properties>
            java.class.path=__CLASSES__
            </properties>
            </vm_arguments>
            <task_queued compile_id='1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.100'/>
            <nmethod compile_id='1' compiler='c1' level='3' size='264' entry='0x1' address='0x1' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' stamp='0.110'/>
            <hotspot_log_done method_count='1' stamps='0.120'/>
            </hotspot_log>
            """.replace("__CLASSES__", classes.toString()));

        JitLogParser.Result result = JitLogAnalyzer.analyze("test", "upload.xml", log, JitLogFormat.HOTSPOT);

        assertThat(result.classLocations()).containsExactly(classes.toString());
        assertThat(result.report().getParserInfo().getLogFile()).isEqualTo("upload.xml");
        assertThat(result.report().getParserInfo().getMainClass()).isEqualTo("com.observe.demo.Test");
        assertThat(result.report().getCompilationTimeline()).isNotEmpty();
        assertThat(result.compiledMethods()).isNotNull();
    }

    @Test
    void collector_preserves_diagnostic_messages() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        Path upload = directory.resolve("upload.xml");
        collector.handleErrorEntry("Cannot read " + upload);
        collector.handleLogEntry("Configured " + directory);

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(snapshot.warnings()).containsExactly("Cannot read " + upload);
        assertThat(snapshot.messages()).containsExactly("Configured " + directory);
    }
}
