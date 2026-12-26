package com.observe.domain.jitlog.parser;

import com.observe.domain.jitlog.extract.cache.CodeCacheEventInfo;
import com.observe.domain.jitlog.extract.compilation_timeline.CompilationTimelineEvent;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * The part of one session's analysis that is persisted as the JSON report
 * file (see SessionReportStore / JsonReportSerializer) and read back whole —
 * parser diagnostics, the compilation timeline, and code-cache events.
 * Compiled methods are deliberately not part of this type: they're persisted
 * separately to the compiled_methods SQL table (CompiledMethodRepository),
 * where they can be paged, filtered and searched, and nothing reads them
 * back from the file. The analysis result carries that half separately.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public final class AnalysisReport {

    private ParserInfo parserInfo;

    @Builder.Default
    private List<CompilationTimelineEvent> compilationTimeline = new ArrayList<>();

    @Builder.Default
    private List<CodeCacheEventInfo> codeCacheEvents = new ArrayList<>();
}
