package com.observe.infrastructure.jitlog.parser;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JitLogPaths {

    private static final Pattern ABSOLUTE_DRIVE = Pattern.compile("^[A-Za-z]:[\\\\/]");

    /**
     * Syntactic absolute-path check, independent of the analyzer OS: drive letters
     * (C:\ or C:/), UNC (\\server or //server) and Unix roots (/) all count on every
     * platform. Drive-relative paths like C:users are not absolute.
     */
    public static boolean isAbsolute(String path) {
        return path.startsWith("/") || path.startsWith("\\\\") || ABSOLUTE_DRIVE.matcher(path).find();
    }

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
