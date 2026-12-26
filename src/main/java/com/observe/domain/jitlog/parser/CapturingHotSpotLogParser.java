package com.observe.domain.jitlog.parser;

import com.chrisnewland.jitwatch.core.IJITListener;
import com.chrisnewland.jitwatch.parser.hotspot.HotSpotLogParser;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class CapturingHotSpotLogParser extends HotSpotLogParser {

    CapturingHotSpotLogParser(IJITListener listener) {
        super(listener);
    }

    @Override
    protected boolean tryHandleHiddenClass(String fqClassName) {
        try {
            return super.tryHandleHiddenClass(fqClassName);
        } catch (IllegalAccessError e) {
            // JITWatch 1.7.0 defines each dumped hidden class in a child class loader, so a
            // lambda implementing a package-private interface fails with IllegalAccessError.
            // The dump file was found, so skip that class and let the rest of the log parse.
            log.warn("Skipping hidden class {} that could not be linked: {}", fqClassName, e.getMessage());
            return true;
        }
    }
}
