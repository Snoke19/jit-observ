package com.observe.domain.histogram;

import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.model.Session;
import com.observe.exception.SessionNotFoundException;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@RequiredArgsConstructor
public class SessionHistogramsService {

    private static final String ATTR_BYTES = "bytes";
    private static final double MILLIS_PER_SECOND = 1_000.0;

    private final SessionService sessionService;
    private final CompiledMethodRepository compiledMethodRepository;

    public List<HistogramPoint> findCompilationTimesHistogram(String workspaceId, String sessionId, int binCount) {
        Session session = sessionService.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        Map<Long, Long> countByDurationMillis = new TreeMap<>();

        compiledMethodRepository.forEachCompilationEntry(session.getId(), entry -> {
            if (entry == null || isC2n(entry)) {
                return;
            }

            Long durationMillis = compilationDurationMillis(entry);
            if (durationMillis != null) {
                countByDurationMillis.merge(durationMillis, 1L, Long::sum);
            }
        });

        return Histogram.bin(countByDurationMillis, binCount).stream()
            .map(bin -> new HistogramPoint(bin.center() / MILLIS_PER_SECOND, bin.count()))
            .toList();
    }

    public List<HistogramPoint> findBytecodeSizesHistogram(String workspaceId, String sessionId, int binCount) {
        Session session = sessionService.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        Map<Long, Long> countByBytecodeSize = new TreeMap<>();

        compiledMethodRepository.forEachLastEmittedCompilation(session.getId(), entry -> {
            Long bytecodeSize = bytecodeSizeBytes(entry);
            if (bytecodeSize != null) {
                countByBytecodeSize.merge(bytecodeSize, 1L, Long::sum);
            }
        });

        return Histogram.bin(countByBytecodeSize, binCount).stream()
            .map(bin -> new HistogramPoint(bin.center(), bin.count()))
            .toList();
    }

    public List<HistogramPoint> findNativeSizesHistogram(String workspaceId, String sessionId, int binCount) {
        Session session = sessionService.findByIdAndWorkspaceId(sessionId, workspaceId)
            .orElseThrow(() -> new SessionNotFoundException(sessionId));

        Map<Long, Long> countByNativeSize = new TreeMap<>();

        compiledMethodRepository.forEachCompilationEntry(session.getId(), entry -> {
            Long nativeSize = nativeSizeBytes(entry);
            if (nativeSize != null) {
                countByNativeSize.merge(nativeSize, 1L, Long::sum);
            }
        });

        return Histogram.bin(countByNativeSize, binCount).stream()
            .map(bin -> new HistogramPoint(bin.center(), bin.count()))
            .toList();
    }

    private Long nativeSizeBytes(CompilationEntry entry) {
        if (entry == null || entry.getTaskDone() == null) {
            return null;
        }

        Long nativeSize = entry.getTaskDone().getNativeSize();

        return nativeSize != null && nativeSize != 0L ? nativeSize : null;
    }

    private Long compilationDurationMillis(CompilationEntry entry) {
        if (entry.getTask() == null || entry.getNmethod() == null) {
            return null;
        }

        Double startSeconds = entry.getTask().getStampSeconds();
        Double endSeconds = entry.getNmethod().getStampSeconds();

        if (isInvalidStamp(startSeconds) || isInvalidStamp(endSeconds)) {
            return null;
        }

        long startMillis = (long) (startSeconds * MILLIS_PER_SECOND);
        long endMillis = (long) (endSeconds * MILLIS_PER_SECOND);

        long durationMillis = endMillis - startMillis;

        return durationMillis >= 0 ? durationMillis : null;
    }

    private boolean isInvalidStamp(Double stampSeconds) {
        return stampSeconds == null || !Double.isFinite(stampSeconds) || stampSeconds == 0.0;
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