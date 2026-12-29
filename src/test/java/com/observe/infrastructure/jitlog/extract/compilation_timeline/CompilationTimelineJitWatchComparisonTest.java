package com.observe.infrastructure.jitlog.extract.compilation_timeline;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.parser.JitLogFormat;
import com.observe.infrastructure.jitlog.extract.TagStamps;
import com.observe.infrastructure.jitlog.extract.TimelineEventTypes;
import com.observe.infrastructure.jitlog.extract.methods.CompiledMethodsExtractor;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventCollector;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchEventSnapshot;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchParserFactory;
import com.observe.infrastructure.jitlog.parser.execution.JitWatchProcessLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

class CompilationTimelineJitWatchComparisonTest {

    @TempDir
    Path directory;

    @Test
    void timelineMatchesJitWatchCompilationTagsForRepeatedAndFailedCompilations() throws Exception {

        Path log = directory.resolve("hotspot.log");

        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/hotspot-stale-compilation.log"))) {
            Files.copy(input, log);
        }

        JitWatchEventCollector collector = new JitWatchEventCollector();
        ILogParser parser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collector);

        JitWatchProcessLock.run(() -> {
            try {
                parser.processLogFile(log.toFile(), collector);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });

        JitWatchEventSnapshot snapshot = collector.snapshot();
        CompiledMethodsInfo compiledMethodsInfo = new CompiledMethodsExtractor(parser.getModel(), List.of()).extract();
        List<CompilationTimelineEvent> timeline = new CompilationTimelineExtractor(snapshot, compiledMethodsInfo).extract();

        List<JITEvent> events = snapshot.jitEvents().stream()
            .filter(event -> TimelineEventTypes.from(event.getEventType()) != null)
            .sorted(Comparator.comparingDouble(event -> {
                JitWatchEventSnapshot.CapturedTag captured = snapshot.capturedTagFor(event);

                Double stamped = captured == null ? null : TagStamps.stampMillis(captured.attributes());
                return stamped != null ? stamped : (double) event.getStamp();
            }))
            .toList();

        assertThat(events).hasSize(4);
        assertThat(timeline).hasSameSizeAs(events);

        for (int i = 0; i < events.size(); i++) {
            JITEvent event = events.get(i);

            IMetaMember member = event.getEventMember();
            assertThat(member).isNotNull();

            JitWatchEventSnapshot.CapturedTag captured = snapshot.capturedTagFor(event);
            assertThat(captured).isNotNull();

            String compileId = captured.attributes().get("compile_id");

            Compilation compilation = member.getCompilationByCompileID(compileId);

            assertThat(compilation).as("compilation %s", compileId).isNotNull();

            Tag originalTag = TimelineEventTypes.from(event.getEventType()) == CompilationTimelineEvent.Type.QUEUE ?
                compilation.getTagTaskQueued() : compilation.getTagNMethod();

            assertThat(originalTag).isNotNull();

            assertThat(captured.attributes()).isEqualTo(originalTag.getAttributes());
            assertThat(timeline.get(i).getCompileId()).isEqualTo(compileId);

            Double expectedMillis = TagStamps.stampMillis(originalTag.getAttributes());

            assertThat(expectedMillis).isNotNull();
            assertThat(timeline.get(i).getTimestampMillis())
                .isCloseTo(expectedMillis, org.assertj.core.data.Offset.offset(0.001));
        }
    }
}
