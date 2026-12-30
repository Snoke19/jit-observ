package com.observe.domain.jitlog.parser;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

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
