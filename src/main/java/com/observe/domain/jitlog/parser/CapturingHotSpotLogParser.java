package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.model.Tag;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;

import java.util.Set;

/**
 * Captures top-level runtime deoptimization/invalidation tags that JITWatch
 * 1.7.0 parses but does not model. Existing tag handling is delegated intact.
 */
final class CapturingHotSpotLogParser extends HotSpotLogParser {

    private static final Set<String> RUNTIME_TAG_NAMES = Set.of(
        "uncommon_trap",
        "make_not_entrant",
        "dependency_failed"
    );

    private static final Set<String> COMPILE_METHOD_TAG_NAMES = Set.of(
        "task_queued",
        "task",
        "nmethod"
    );

    private final ParseCollector collector;

    CapturingHotSpotLogParser(ParseCollector collector) {
        super(collector);
        this.collector = collector;
    }

    @Override
    protected void handleTag(Tag tag) {
        super.handleTag(tag);
        if (tag == null) return;

        String name = tag.getName();
        if (RUNTIME_TAG_NAMES.contains(name)) {
            collector.captureRuntimeTag(tag);
        } else if (COMPILE_METHOD_TAG_NAMES.contains(name)) {
            captureCompileMethod(tag);
        }
    }

    private void captureCompileMethod(Tag tag) {
        if (tag.getAttributes() == null) return;

        String compileId = tag.getAttributes().get("compile_id");
        String method = tag.getAttributes().get("method");
        if (compileId != null && !compileId.isBlank() && method != null && !method.isBlank()) {
            collector.captureCompileMethod(compileId, method);
        }
    }
}
