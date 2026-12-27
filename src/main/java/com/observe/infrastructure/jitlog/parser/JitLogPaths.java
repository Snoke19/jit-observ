package com.observe.infrastructure.jitlog.parser;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.Files;
import java.nio.file.Path;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogPaths {

    public static boolean isDirectory(Path path) {
        return Files.isDirectory(path) && Files.isReadable(path);
    }

    public static boolean isFile(Path path) {
        return Files.isRegularFile(path) && Files.isReadable(path);
    }

    public static boolean isFileOrDirectory(Path path) {
        return isDirectory(path) || isFile(path);
    }
}
