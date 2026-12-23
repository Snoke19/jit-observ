package com.observe.domain.histogram;

import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompilationKind;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionHistogramsServiceTest {

    private static final String WORKSPACE_ID = "ws-1";
    private static final UUID SESSION_ID = UUID.randomUUID();
    private static final String SESSION_ID_TEXT = SESSION_ID.toString();

    @Mock
    private SessionService sessionService;

    @Mock
    private CompiledMethodRepository compiledMethodRepository;

    private SessionHistogramsService service;

    private static CompilationEntry compilation(String compileId,
                                                Double taskStamp,
                                                Double nmethodStamp,
                                                CompilationKind kind,
                                                String bytes,
                                                Long nativeSize) {
        CompilationEntry.CompilationEntryBuilder builder = CompilationEntry.builder().compileId(compileId);

        if (taskStamp != null) {
            builder.task(CompilationEntry.TaskInfo.builder().stampMillis(taskStamp).build());
        }
        if (nmethodStamp != null) {
            builder.nmethod(CompilationEntry.NmethodInfo.builder()
                .stampMillis(nmethodStamp)
                .compilationKind(kind)
                .attributes(bytes == null ? Map.of() : Map.of("bytes", bytes))
                .build());
        }
        if (nativeSize != null) {
            builder.taskDone(CompilationEntry.TaskDoneInfo.builder().nativeSize(nativeSize).build());
        }
        return builder.build();
    }

    @BeforeEach
    void setUp() {
        service = new SessionHistogramsService(sessionService, compiledMethodRepository);
    }

    private void sessionExists() {
        when(sessionService.findByIdAndWorkspaceId(SESSION_ID_TEXT, WORKSPACE_ID))
            .thenReturn(Optional.of(Session.builder()
                .id(SESSION_ID)
                .name("session")
                .state(Session.State.DONE)
                .status(Session.Status.OK)
                .workspaceId(WORKSPACE_ID)
                .build()));
    }

    private void stubCompilationEntries(List<CompilationEntry> entries) {
        doAnswer(invocation -> {
            Consumer<CompilationEntry> consumer = invocation.getArgument(1);
            entries.forEach(consumer);
            return null;
        }).when(compiledMethodRepository).forEachCompilationEntry(eq(SESSION_ID), any());
    }

    private void stubLastEmittedCompilations(List<CompilationEntry> entries) {
        doAnswer(invocation -> {
            Consumer<CompilationEntry> consumer = invocation.getArgument(1);
            entries.forEach(consumer);
            return null;
        }).when(compiledMethodRepository).forEachLastEmittedCompilation(eq(SESSION_ID), any());
    }

    @Test
    void unknown_session_throws_session_not_found() {
        when(sessionService.findByIdAndWorkspaceId(SESSION_ID_TEXT, WORKSPACE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID_TEXT))
            .isInstanceOf(SessionNotFoundException.class);
    }

    @Test
    void compilation_times_returns_millis_and_skips_c2n_and_invalid_stamps() {
        sessionExists();
        stubCompilationEntries(List.of(
            compilation("1", 105.0, 110.0, null, null, null),
            compilation("2", 1000.0, 1010.0, CompilationKind.C2N, null, null),
            compilation("3", 0.0, 1020.0, null, null, null),
            compilation("4", null, 1030.0, null, null, null),
            compilation("5", 1040.0, null, null, null, null)
        ));

        List<HistogramPoint> result = service.findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(new HistogramPoint(5.0, 1));
    }

    @Test
    void compilation_times_aggregates_duplicate_durations_in_ascending_order() {
        sessionExists();
        stubCompilationEntries(List.of(
            compilation("1", 105.0, 110.0, null, null, null),
            compilation("2", 105.0, 110.0, null, null, null),
            compilation("3", 105.0, 125.0, null, null, null)
        ));

        List<HistogramPoint> result = service.findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(
            new HistogramPoint(5.0, 2),
            new HistogramPoint(20.0, 1)
        );
    }

    @Test
    void compilation_times_truncates_each_endpoint_before_subtraction_like_jitwatch() {
        // JITWatch converts each endpoint independently: (long)(105.1) - (long)(100.9) = 105 - 100 = 5.
        // Casting only the difference would give (long)(105.1 - 100.9) = (long)(4.2) = 4.
        sessionExists();
        stubCompilationEntries(List.of(
            compilation("1", 100.9, 105.1, null, null, null),
            compilation("2", 200.5, 207.9, null, null, null)
        ));

        List<HistogramPoint> result = service.findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(
            new HistogramPoint(5.0, 1),   // 105 - 100 = 5
            new HistogramPoint(7.0, 1)    // 207 - 200 = 7
        );
    }

    @Test
    void compilation_times_handles_integer_millisecond_timestamps() {
        sessionExists();
        stubCompilationEntries(List.of(
            compilation("1", 1000.0, 1005.0, null, null, null),
            compilation("2", 2000.0, 2010.0, null, null, null)
        ));

        List<HistogramPoint> result = service.findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(
            new HistogramPoint(5.0, 1),
            new HistogramPoint(10.0, 1)
        );
    }

    @Test
    void compilation_times_skips_negative_durations() {
        sessionExists();
        stubCompilationEntries(List.of(
            compilation("1", 110.0, 105.0, null, null, null),  // end < start → negative
            compilation("2", 100.0, 105.0, null, null, null)   // valid
        ));

        List<HistogramPoint> result = service.findCompilationTimesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(new HistogramPoint(5.0, 1));
    }

    @Test
    void bytecode_sizes_uses_exact_values_and_skips_unusable_bytes() {
        sessionExists();
        stubLastEmittedCompilations(List.of(
            compilation("1", 1.0, 1.1, null, "0", null),
            compilation("2", 1.2, 1.3, null, "100", null),
            compilation("3", 1.4, 1.5, null, "not-a-number", null),
            compilation("4", 1.6, 1.7, null, null, null)
        ));

        List<HistogramPoint> result = service.findBytecodeSizesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(new HistogramPoint(0.0, 1), new HistogramPoint(100.0, 1));
    }

    @Test
    void native_sizes_skips_zero_and_missing_and_counts_each_compilation() {
        sessionExists();
        stubCompilationEntries(List.of(
            compilation("1", 1.0, 1.1, null, null, 120L),
            compilation("2", 1.2, 1.3, null, null, 120L),
            compilation("3", 1.4, 1.5, null, null, 0L),
            compilation("4", 1.6, 1.7, null, null, null)
        ));

        List<HistogramPoint> result = service.findNativeSizesHistogram(WORKSPACE_ID, SESSION_ID_TEXT);

        assertThat(result).containsExactly(new HistogramPoint(120.0, 2));
    }
}
