package com.observe.domain.histogram;

import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionNotFoundException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

@RequiredArgsConstructor
public class SessionHistogramsService {

    private static final String ATTR_BYTES = "bytes";

    @NonNull
    private final SessionService sessionService;

    @NonNull
    private final CompiledMethodRepository compiledMethodRepository;

    public List<HistogramPoint> findCompilationTimesHistogram(String workspaceId, String sessionId) {
        return buildHistogram(workspaceId, sessionId,
            compiledMethodRepository::forEachCompilationEntry,
            this::compilationDurationMillis);
    }

    public List<HistogramPoint> findBytecodeSizesHistogram(String workspaceId, String sessionId) {
        return buildHistogram(workspaceId, sessionId,
            compiledMethodRepository::forEachLastEmittedCompilation,
            this::bytecodeSizeBytes);
    }

    public List<HistogramPoint> findNativeSizesHistogram(String workspaceId, String sessionId) {
        return buildHistogram(workspaceId, sessionId,
            compiledMethodRepository::forEachCompilationEntry,
            this::nativeSizeBytes);
    }

    private List<HistogramPoint> buildHistogram(String workspaceId,
                                                String sessionId,
                                                BiConsumer<UUID, Consumer<CompilationEntry>> iter,
                                                Function<CompilationEntry, Long> extractor) {
        Session session = sessionService.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        Map<Long, Long> countByValue = new HashMap<>();

        iter.accept(session.getId(), entry -> {
            if (entry == null) return;

            Long value = extractor.apply(entry);
            if (value != null) {
                countByValue.merge(value, 1L, Long::sum);
            }
        });

        return Histogram.aggregate(countByValue).stream()
            .map(bin -> new HistogramPoint(bin.value(), bin.count()))
            .toList();
    }

    private Long nativeSizeBytes(CompilationEntry entry) {
        if (entry == null || entry.getTaskDone() == null) return null;

        Long nativeSize = entry.getTaskDone().getNativeSize();

        return nativeSize != null && nativeSize != 0L ? nativeSize : null;
    }

    private Long compilationDurationMillis(CompilationEntry entry) {
        if (entry == null || isC2n(entry)) return null;
        if (entry.getTask() == null || entry.getNmethod() == null) return null;

        Double startMillisValue = entry.getTask().getStampMillis();
        Double endMillisValue = entry.getNmethod().getStampMillis();

        if (isInvalidStamp(startMillisValue) || isInvalidStamp(endMillisValue)) {
            return null;
        }

        long startMillis = startMillisValue.longValue();
        long endMillis = endMillisValue.longValue();

        long durationMillis = endMillis - startMillis;

        return durationMillis >= 0 ? durationMillis : null;
    }

    private boolean isInvalidStamp(Double stampMillis) {
        return stampMillis == null || !Double.isFinite(stampMillis) || stampMillis == 0.0;
    }

    private boolean isC2n(CompilationEntry entry) {
        return entry.getNmethod() != null && entry.getNmethod().isC2n();
    }

    private Long bytecodeSizeBytes(CompilationEntry entry) {
        if (entry == null || entry.getNmethod() == null || entry.getNmethod().getAttributes() == null) {
            return null;
        }

        String bytes = entry.getNmethod().getAttributes().get(ATTR_BYTES);

        if (bytes == null || bytes.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(bytes);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}