package com.observe.infrastructure.jitlog.parser.execution;

import com.chrisnewland.jitwatch.model.EventType;
import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.JITEvent;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.CompilationTimelineEvent;
import com.observe.domain.jitlog.JitLogFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class JitWatchEventCollectorTest {

    @TempDir
    Path tempDir;

    private static String compilationLog(String compileId, boolean includeCompiler) {
        String compiler = includeCompiler ? "compiler='c1'" : "";
        return """
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
            <task_queued compile_id='%s' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' level='3' stamp='0.100'/>
            <nmethod compile_id='%s' %s level='3' size='264' entry='0x000001' address='0x000001' method='java.lang.String hashCode ()I' bytes='60' count='1' iicount='1' stamp='0.110'/>
            <hotspot_log_done method_count='1' stamps='0.120'/>
            </hotspot_log>
            """.formatted(compileId, compileId, compiler);
    }

    @Test
    void handle_error_is_recorded_as_a_parse_error() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleError("title", "body");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.parseErrors()).containsExactly("title: body");
        assertThat(snapshot.warnings()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
    }

    @Test
    void fresh_collector_has_empty_channels() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.warnings()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
        assertThat(snapshot.capturedTags()).isEmpty();
    }

    @Test
    void log_entries_are_recorded_as_informational() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleLogEntry("Adding configured classpath: file:/app/target/classes/");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.messages()).containsExactly("Adding configured classpath: file:/app/target/classes/");
        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.warnings()).isEmpty();
    }

    @Test
    void jit_events_are_collected_in_callback_order() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        JITEvent queue = new JITEvent(1_000L, EventType.QUEUE, null);
        JITEvent nmethod = new JITEvent(2_000L, EventType.NMETHOD_C1, null);

        collector.handleJITEvent(queue);
        collector.handleJITEvent(nmethod);

        assertThat(collector.snapshot().jitEvents()).containsExactly(queue, nmethod);
    }

    @Test
    void severity_is_decided_by_the_channel_not_the_message_text() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleLogEntry("Adding parsed classpath: Error occurs here: not an error");
        collector.handleErrorEntry("mentions errors: no parse error");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.messages()).hasSize(1);
        assertThat(snapshot.warnings()).hasSize(1);
        assertThat(snapshot.parseErrors()).isEmpty();
    }

    @Test
    void error_entries_use_the_legacy_warnings_channel_with_mixed_severities() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.handleErrorEntry("Missing Compiler attribute <nmethod compile_id='7'/>");
        collector.handleErrorEntry("Hidden/dynamic class files could not be located; see parse log for details.");
        JitWatchEventSnapshot snapshot = collector.snapshot();

        // JITWatch 1.7 sends mixed severities through this callback. The public
        // warnings contract is retained; hasParseError remains a separate status.
        assertThat(snapshot.warnings()).containsExactly(
            "Missing Compiler attribute <nmethod compile_id='7'/>",
            "Hidden/dynamic class files could not be located; see parse log for details.");
        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
    }

    @Test
    void read_start_clears_previous_parse_state_for_collector_reuse() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent oldEvent = new JITEvent(1_000, EventType.QUEUE, member);

        collector.handleReadStart();
        collector.handleError("old error", "old body");
        collector.handleErrorEntry("old warning");
        collector.handleLogEntry("old message");
        collector.captureTag(new Tag("task_queued", "compile_id='old'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(oldEvent);
        collector.captureTag(new Tag("task_queued", "compile_id='stale'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleReadComplete();

        // JITWatch emits configuration messages before the next read-start callback.
        collector.handleLogEntry("new configuration");
        collector.handleReadStart();

        JitWatchEventSnapshot reset = collector.snapshot();
        assertThat(reset.parseErrors()).isEmpty();
        assertThat(reset.warnings()).isEmpty();
        assertThat(reset.messages()).containsExactly("new configuration");
        assertThat(reset.jitEvents()).isEmpty();
        assertThat(reset.capturedTags()).isEmpty();

        JITEvent newEvent = new JITEvent(2_000, EventType.QUEUE, member);
        collector.handleJITEvent(newEvent);
        JitWatchEventSnapshot reused = collector.snapshot();
        assertThat(reused.jitEvents()).containsExactly(newEvent);
        assertThat(reused.capturedTags()).isEmpty();
    }

    @Test
    void null_jit_event_is_ignored_and_does_not_consume_pending_tags() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, member);

        collector.handleJITEvent(null);

        assertThat(collector.snapshot().jitEvents()).isEmpty();
        assertThat(collector.snapshot().capturedTags()).isEmpty();

        JITEvent event = new JITEvent(1_000, EventType.QUEUE, member);
        collector.handleJITEvent(event);

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(snapshot.jitEvents()).containsExactly(event);
        assertThat(snapshot.capturedTagFor(event)).isNotNull();
        assertThat(snapshot.capturedTagFor(event).attributes()).containsEntry("compile_id", "7");
    }

    @Test
    void read_start_during_active_read_clears_all_in_progress_entries() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent event = new JITEvent(1_000, EventType.QUEUE, member);

        collector.handleReadStart();
        collector.handleError("err", "body");
        collector.handleErrorEntry("warn");
        collector.handleLogEntry("msg");
        collector.captureTag(new Tag("task_queued", "compile_id='1'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(event);

        // An aborted read restarts before read-complete: readActive is true here.
        collector.handleReadStart();

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(collector.isParseCompleted()).isFalse();
        assertThat(snapshot.parseErrors()).isEmpty();
        assertThat(snapshot.warnings()).isEmpty();
        assertThat(snapshot.messages()).isEmpty();
        assertThat(snapshot.jitEvents()).isEmpty();
        assertThat(snapshot.capturedTags()).isEmpty();
    }

    @Test
    void read_start_after_completion_discards_only_entries_from_the_previous_read() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        collector.handleReadStart();
        collector.handleError("old error", "old body");
        collector.handleErrorEntry("old warning");
        collector.handleLogEntry("old message");
        collector.handleReadComplete();

        collector.handleError("new error", "new body");
        collector.handleErrorEntry("new warning");
        collector.handleLogEntry("new message");
        collector.handleReadStart();

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(snapshot.parseErrors()).containsExactly("new error: new body");
        assertThat(snapshot.warnings()).containsExactly("new warning");
        assertThat(snapshot.messages()).containsExactly("new message");
    }

    @Test
    void parse_completed_tracks_read_lifecycle() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        assertThat(collector.isParseCompleted()).isFalse();

        collector.handleReadStart();
        assertThat(collector.isParseCompleted()).isFalse();

        collector.handleReadComplete();
        assertThat(collector.isParseCompleted()).isTrue();

        collector.handleReadStart();
        assertThat(collector.isParseCompleted()).isFalse();
    }

    @Test
    void matching_tag_is_associated_by_event_identity() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent first = new EqualJitEvent(1_000, member);
        JITEvent second = new EqualJitEvent(1_000, member);

        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(first);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(first).isEqualTo(second);
        assertThat(snapshot.capturedTagFor(first)).isNotNull();
        assertThat(snapshot.capturedTagFor(first).attributes()).containsEntry("compile_id", "7");
        assertThat(snapshot.capturedTagFor(second)).isNull();
    }

    @Test
    void type_mismatch_leaves_pending_tag_for_the_matching_event() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent mismatched = new JITEvent(1_000, EventType.NMETHOD_C1, member);
        JITEvent matching = new JITEvent(1_000, EventType.QUEUE, member);

        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(mismatched);
        collector.handleJITEvent(matching);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.capturedTagFor(mismatched)).isNull();
        assertThat(snapshot.capturedTagFor(matching)).isNotNull();
        assertThat(snapshot.capturedTagFor(matching).attributes()).containsEntry("compile_id", "7");
    }

    @Test
    void member_mismatch_leaves_pending_tag_for_the_matching_event() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember expectedMember = mock(IMetaMember.class);
        IMetaMember otherMember = mock(IMetaMember.class);
        JITEvent mismatched = new JITEvent(1_000, EventType.QUEUE, otherMember);
        JITEvent matching = new JITEvent(1_000, EventType.QUEUE, expectedMember);

        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, expectedMember);
        collector.handleJITEvent(mismatched);
        collector.handleJITEvent(matching);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.capturedTagFor(mismatched)).isNull();
        assertThat(snapshot.capturedTagFor(matching)).isNotNull();
        assertThat(snapshot.capturedTagFor(matching).attributes()).containsEntry("compile_id", "7");
    }

    @Test
    void unrelated_event_does_not_consume_pending_tag() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent taskEvent = new JITEvent(1_000, EventType.TASK, member);
        JITEvent queueEvent = new JITEvent(2_000, EventType.QUEUE, member);

        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(taskEvent);
        collector.handleJITEvent(queueEvent);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.capturedTagFor(taskEvent)).isNull();
        assertThat(snapshot.capturedTagFor(queueEvent)).isNotNull();
        assertThat(snapshot.capturedTagFor(queueEvent).attributes()).containsEntry("compile_id", "7");
    }

    @Test
    void multiple_pending_tags_each_match_their_own_event() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember memberA = mock(IMetaMember.class);
        IMetaMember memberB = mock(IMetaMember.class);
        JITEvent eventA = new JITEvent(1_000, EventType.QUEUE, memberA);
        JITEvent eventB = new JITEvent(2_000, EventType.QUEUE, memberB);

        collector.captureTag(new Tag("task_queued", "compile_id='1'", true),
            CompilationTimelineEvent.Type.QUEUE, memberA);
        collector.captureTag(new Tag("task_queued", "compile_id='2'", true),
            CompilationTimelineEvent.Type.QUEUE, memberB);
        collector.handleJITEvent(eventB);
        collector.handleJITEvent(eventA);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.capturedTagFor(eventA)).isNotNull();
        assertThat(snapshot.capturedTagFor(eventA).attributes()).containsEntry("compile_id", "1");
        assertThat(snapshot.capturedTagFor(eventB)).isNotNull();
        assertThat(snapshot.capturedTagFor(eventB).attributes()).containsEntry("compile_id", "2");
    }

    @Test
    void repeated_compilations_of_same_method_and_type_associate_correctly() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent first = new JITEvent(1_000, EventType.QUEUE, member);
        JITEvent second = new JITEvent(2_000, EventType.QUEUE, member);

        collector.captureTag(new Tag("task_queued", "compile_id='1'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(first);
        collector.captureTag(new Tag("task_queued", "compile_id='2'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(second);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.capturedTagFor(first).attributes()).containsEntry("compile_id", "1");
        assertThat(snapshot.capturedTagFor(second).attributes()).containsEntry("compile_id", "2");
    }

    @Test
    void consumed_tag_is_not_attached_to_a_later_event() {
        JitWatchEventCollector collector = new JitWatchEventCollector();
        IMetaMember member = mock(IMetaMember.class);
        JITEvent first = new JITEvent(1_000, EventType.QUEUE, member);
        JITEvent second = new JITEvent(1_000, EventType.QUEUE, member);

        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, member);
        collector.handleJITEvent(first);
        collector.handleJITEvent(second);
        JitWatchEventSnapshot snapshot = collector.snapshot();

        assertThat(snapshot.capturedTagFor(first)).isNotNull();
        assertThat(snapshot.capturedTagFor(second)).isNull();
    }

    @Test
    void real_parser_reuse_discards_previous_parse_and_retains_new_classpath_messages() throws Exception {
        Path firstClasses = Files.createDirectories(tempDir.resolve("first-classes"));
        Path secondClasses = Files.createDirectories(tempDir.resolve("second-classes"));
        Path firstLog = tempDir.resolve("first.log");
        Path secondLog = tempDir.resolve("second.log");
        Files.writeString(firstLog, compilationLog("1", false));
        Files.writeString(secondLog, compilationLog("2", true));

        JitWatchEventCollector collector = new JitWatchEventCollector();
        ILogParser firstParser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collector);
        firstParser.getConfig().setClassLocations(new ArrayList<>(List.of(firstClasses.toString())));
        JitWatchProcessLock.run(() -> {
            try {
                firstParser.processLogFile(firstLog.toFile(), collector);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        JitWatchEventSnapshot first = collector.snapshot();

        assertThat(first.jitEvents()).isNotEmpty();
        assertThat(first.warnings()).anyMatch(warning -> warning.contains("Missing Compiler attribute"));
        assertThat(first.messages()).anyMatch(message -> message.contains("first-classes"));

        ILogParser secondParser = JitWatchParserFactory.create(JitLogFormat.HOTSPOT, collector);
        secondParser.getConfig().setClassLocations(new ArrayList<>(List.of(secondClasses.toString())));
        JitWatchProcessLock.run(() -> {
            try {
                secondParser.processLogFile(secondLog.toFile(), collector);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        JitWatchEventSnapshot second = collector.snapshot();

        assertThat(second.jitEvents()).hasSize(2);
        assertThat(second.jitEvents()).noneMatch(event ->
            first.jitEvents().stream().anyMatch(oldEvent -> oldEvent == event));
        assertThat(second.parseErrors()).isEmpty();
        assertThat(second.warnings()).noneMatch(warning -> warning.contains("Missing Compiler attribute"));
        assertThat(second.messages()).anyMatch(message -> message.contains("second-classes"));
        assertThat(second.messages()).noneMatch(message -> message.contains("first-classes"));
        assertThat(second.capturedTags()).hasSize(2);
        assertThat(second.capturedTags().values()).allSatisfy(tag ->
            assertThat(tag.attributes()).containsEntry("compile_id", "2"));
    }

    @Test
    void null_member_pending_tag_is_never_associated_with_any_event() {
        JitWatchEventCollector collector = new JitWatchEventCollector();

        collector.captureTag(new Tag("task_queued", "compile_id='7'", true),
            CompilationTimelineEvent.Type.QUEUE, null);

        JITEvent nullMemberEvent = new JITEvent(1_000, EventType.QUEUE, null);
        collector.handleJITEvent(nullMemberEvent);

        JITEvent nonNullMemberEvent = new JITEvent(2_000, EventType.QUEUE, mock(IMetaMember.class));
        collector.handleJITEvent(nonNullMemberEvent);

        JitWatchEventSnapshot snapshot = collector.snapshot();
        assertThat(snapshot.capturedTagFor(nullMemberEvent)).isNull();
        assertThat(snapshot.capturedTagFor(nonNullMemberEvent)).isNull();
    }

    private static final class EqualJitEvent extends JITEvent {
        private EqualJitEvent(long stamp, IMetaMember member) {
            super(stamp, EventType.QUEUE, member);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EqualJitEvent;
        }

        @Override
        public int hashCode() {
            return 1;
        }
    }
}
