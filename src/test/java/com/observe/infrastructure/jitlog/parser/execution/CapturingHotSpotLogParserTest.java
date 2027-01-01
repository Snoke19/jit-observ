package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.ILogParseErrorListener;
import com.chrisnewland.jitwatch.util.ClassUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CapturingHotSpotLogParserTest {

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

    @Test
    void captures_task_queued_and_nmethod_tags_with_the_emitted_events() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);

        JitWatchEventCollector collector = new JitWatchEventCollector();
        CapturingHotSpotLogParser parser = new CapturingHotSpotLogParser(collector);
        parser.getConfig().setClassLocations(new ArrayList<>(List.of(tempDir.toString())));
        JitWatchProcessLock.run(() -> {
            try {
                parser.processLogFile(log.toFile(), collector);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(snapshot.capturedTags()).hasSize(2);
        assertThat(snapshot.capturedTags().values())
            .extracting(JitWatchEventSnapshot.CapturedTag::attributes)
            .allSatisfy(attributes -> assertThat(attributes).containsEntry("compile_id", "7"));
        assertThat(snapshot.jitEvents())
            .allSatisfy(event -> assertThat(snapshot.capturedTagFor(event)).isNotNull());
    }

    @Test
    void parses_normally_when_listener_is_not_the_collector() throws Exception {
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, LOG);

        IJITListener listener = mock(IJITListener.class);
        ILogParseErrorListener errors = mock(ILogParseErrorListener.class);
        CapturingHotSpotLogParser parser = new CapturingHotSpotLogParser(listener);
        parser.getConfig().setClassLocations(new ArrayList<>(List.of(tempDir.toString())));
        JitWatchProcessLock.run(() -> {
            try {
                parser.processLogFile(log.toFile(), errors);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(parser.getSplitLog()).isNotNull();
        verify(listener, atLeastOnce()).handleJITEvent(any());
    }

    @Test
    void try_handle_hidden_class_returns_false_for_a_regular_class_name() {
        CapturingHotSpotLogParser parser = new CapturingHotSpotLogParser(mock(IJITListener.class));

        assertThat(parser.tryHandleHiddenClass("java.lang.String")).isFalse();
    }

    @Test
    void try_handle_hidden_class_skips_a_dumped_class_that_fails_to_link() throws Exception {
        Path classes = compileHiddenClassScenario();
        Path log = tempDir.resolve("log.xml");
        Files.writeString(log, """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <hotspot_log_done method_count='0' stamps='0.0'/>
            </hotspot_log>
            """);

        JitWatchEventCollector collector = new JitWatchEventCollector();
        CapturingHotSpotLogParser parser = new CapturingHotSpotLogParser(collector);
        parser.getConfig().setClassLocations(new ArrayList<>(List.of(classes.toString())));
        try {
            JitWatchProcessLock.run(() -> {
                try {
                    parser.processLogFile(log.toFile(), collector);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
                // t.Impl implements the package-private t.HiddenIface; defining it in
                // JITWatch's child class loader makes the interface inaccessible.
                assertThat(parser.tryHandleHiddenClass("t.Impl/0x1")).isTrue();
                assertThat(parser.getModel().getPackageManager().getMetaClass("t.Impl")).isNull();
            });
        } finally {
            JitWatchProcessLock.run(ClassUtil::clear);
        }
    }

    private Path compileHiddenClassScenario() throws Exception {
        Path sources = Files.createDirectories(tempDir.resolve("src/t"));
        Path classes = Files.createDirectories(tempDir.resolve("classes"));
        Path iface = Files.writeString(sources.resolve("HiddenIface.java"),
            "package t; interface HiddenIface {}");
        Path impl = Files.writeString(sources.resolve("Impl.java"),
            "package t; public class Impl implements HiddenIface {}");

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).as("JDK compiler").isNotNull();
        int exit = compiler.run(null, null, null,
            "-d", classes.toString(), iface.toString(), impl.toString());
        assertThat(exit).isZero();
        return classes;
    }
}
