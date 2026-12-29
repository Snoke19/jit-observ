package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.SplitLog;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class LineCountExtractor {

    @NonNull
    private final ILogParser parser;

    void extract(ParserInfo info) {
        SplitLog splitLog = parser.getSplitLog();
        if (splitLog == null) return;

        info.setHeaderLines(splitLog.getHeaderLines().size());
        info.setClassLoaderLines(splitLog.getClassLoaderLines().size());
        info.setCompilationLines(splitLog.getCompilationLines().size());
        info.setAssemblyLines(splitLog.getAssemblyLines().size());
    }
}
