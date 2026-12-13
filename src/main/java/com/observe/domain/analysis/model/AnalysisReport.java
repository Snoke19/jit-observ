package com.observe.domain.analysis.model;

import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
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
    private CompiledMethodsInfo compiledMethodsInfo;

    /**
     * Session-wide QUEUE/NMETHOD events. Initializing the field keeps reports
     * written before this property existed backward-compatible (empty timeline).
     */
    @Builder.Default
    private List<CompilationTimelineEvent> compilationTimeline = new ArrayList<>();
}
