package com.observe.infrastructure.jitlog.extract.info;

import com.observe.domain.jitlog.extract.info.ParserInfo;
import com.observe.infrastructure.jitlog.extract.info.records.ParserInfoContext;

import java.util.Objects;

public class ParserInfoExtractor {

    private final ParserInfoContext context;

    public ParserInfoExtractor(ParserInfoContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public ParserInfo extract() {
        ParserInfo info = new ParserInfo();

        new MetadataExtractor(context.parser(), context.session(), context.parser().getModel(), context.parseCompleted()).extract(info);
        new LineCountExtractor(context.parser()).extract(info);
        new HeaderInfoExtractor(context.logFile(), context.session()).extract(info);

        info.setModelClassesCount(ModelClassCounter.count(context.parser().getModel().getPackageManager()));
        info.setLoggedClassLocationsCount(context.classpath().classLocations().size());

        new DiagnosticsExtractor(context.classpath(), context.diagnostics(), context.parser()).extract(info);

        return info;
    }
}
