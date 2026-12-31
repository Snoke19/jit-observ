package com.observe.infrastructure.jitlog.extract.props.classpath;

import com.observe.infrastructure.jitlog.parser.JitLogPaths;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LambdaDumpResolver {

    public static Optional<String> resolve(String rawPath, List<String> warnings) {
        return PathEntryValidator.validate(
            rawPath,
            warnings,
            "lambda proxy dump directory",
            "directory",
            JitLogPaths::isDirectory,
            Path::of
        ).map(Path::toString);
    }
}