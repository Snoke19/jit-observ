package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.Compilation;
import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.model.Task;
import com.observe.domain.analysis.model.methods.CompilationEntry;
import com.observe.domain.analysis.model.methods.CompilationKind;
import com.observe.domain.analysis.model.methods.Compiler;
import com.observe.domain.analysis.model.methods.Level;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

/**
 * Maps one JITWatch {@link Compilation} into our own {@link CompilationEntry}.
 * Split out of {@link CompiledMethodsExtractor} so that class is left to do
 * only tree-walking and assembly; this is the one place that knows which
 * JITWatch attribute name feeds which entry field.
 */
public final class CompilationEntryMapper {

    private static final String BACK_EDGE_COUNT = "backedge_count";
    private static final String BLOCKING = "blocking";
    private static final String SUCCESS = "success";

    private CompilationEntryMapper() {
    }

    static CompilationEntry toEntry(Compilation compilation) {
        Tag nMethod = compilation.getTagNMethod();
        Tag queued = compilation.getTagTaskQueued();
        Task task = compilation.getTagTask();
        Tag taskDone = compilation.getTagTaskDone();

        String compilerName = compilation.getCompiledAttribute(ATTR_COMPILER);
        String compileKind = compilation.getCompiledAttribute(ATTR_COMPILE_KIND);
        int level = compilation.getLevel();

        CompilationEntry.CompilationTags tags =
            CompilationEntry.CompilationTags.builder()
                .taskQueued(toTagData(queued))
                .task(toTagData(task))
                .nmethod(toTagData(nMethod))
                .taskDone(toTagData(taskDone))
                .build();

        return CompilationEntry.builder()
            .compileId(compilation.getCompileID())
            .compiler(Compiler.classify(compilerName))
            .compilationKind(CompilationKind.from(compileKind))
            .level(Level.fromValue(level).orElse(null))
            .osrBci(osrBci(compilation))
            .bytes(TagValues.longValue(task, ATTR_BYTES))
            .count(firstNonNull(t -> TagValues.longValue(t, ATTR_COUNT), taskDone, task))
            .backEdgeCount(firstNonNull(t -> TagValues.longValue(t, BACK_EDGE_COUNT), taskDone, task))
            .blocking(firstNonNull(t -> TagValues.bool(t, BLOCKING), task, queued))
            .taskSuccess(TagValues.bool(taskDone, SUCCESS))
            .nativeSize(TagValues.longValue(taskDone, ATTR_NMSIZE))
            .iicount(TagValues.longValue(queued, ATTR_IICOUNT))
            .tags(tags)
            .build();
    }

    private static Integer osrBci(Compilation compilation) {
        if (!compilation.isOSR()) return null;

        int parsedBci = compilation.getOSRBCI();
        return parsedBci >= 0 ? parsedBci : null;
    }

    /**
     * Returns the first non-null value extracted from the candidate tags, in order.
     * Used where JITWatch logs a given attribute on more than one tag depending on
     * log format version — e.g. {@code count}/{@code backedge_count} normally on
     * {@code <task_done>} but sometimes only on {@code <task>}; {@code blocking} on
     * either {@code <task>} or {@code <task_queued>}.
     */
    private static <T> T firstNonNull(Function<Tag, T> extractor, Tag... candidates) {
        for (Tag candidate : candidates) {
            T value = extractor.apply(candidate);
            if (value != null) {
                return value;
            }
        }

        return null;
    }

    private static CompilationEntry.TagData toTagData(Tag tag) {
        if (tag == null) return null;

        return CompilationEntry.TagData.builder()
            .tagName(tag.getName())
            .stampSeconds(TagValues.stampSeconds(tag))
            .attributes(copyOf(tag.getAttributes()))
            .children(tag.getChildren().stream().map(CompilationEntryMapper::toTagData).collect(Collectors.toList()))
            .reconstructedXml(tag.toString())
            .build();
    }

    private static Map<String, String> copyOf(Map<String, String> attributes) {
        return attributes == null
            ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }
}