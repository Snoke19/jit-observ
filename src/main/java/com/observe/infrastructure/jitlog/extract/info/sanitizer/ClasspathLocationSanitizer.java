package com.observe.infrastructure.jitlog.extract.info.sanitizer;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

@RequiredArgsConstructor
public final class ClasspathLocationSanitizer {

    public static final ClasspathLocationSanitizer STANDARD =
        new ClasspathLocationSanitizer(ClasspathLocationRule.standardRules());

    private static final Pattern DRIVE = Pattern.compile("^[A-Za-z]:");

    @NonNull
    private final List<ClasspathLocationRule> rules;

    private static String normalize(String path, boolean rooted) {
        Deque<String> segments = new ArrayDeque<>();

        for (String segment : path.split("/")) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }

            if (segment.equals("..") && !segments.isEmpty() && !segments.peekLast().equals("..")) {
                segments.removeLast();
            } else if (!segment.equals("..") || !rooted) {
                segments.addLast(segment);
            }
        }

        return String.join("/", segments);
    }

    private static String filenameOnly(String path) {
        String trimmed = path.replaceAll("/+$", "");
        int separator = trimmed.lastIndexOf('/');
        String name = separator < 0 ? trimmed : trimmed.substring(separator + 1);

        return name.isEmpty() ? "..." : ".../" + name;
    }

    private static String uncFilename(String path) {
        String[] parts = path.split("/+");
        // A server or share name alone is not a filename.
        return parts.length <= 3 ? "..." : filenameOnly(path);
    }

    public String sanitize(String location) {
        if (location == null || location.isBlank()) {
            return location;
        }

        String path = location.strip().replace('\\', '/');
        if (path.regionMatches(true, 0, "file:", 0, 5)) {
            try {
                path = URLDecoder.decode(path.substring(5).replace("+", "%2B"), StandardCharsets.UTF_8)
                    .replace('\\', '/');
            } catch (IllegalArgumentException invalidEncoding) {
                return "...";
            }

            // A URI authority can contain a machine name. Treat it like a UNC path.
            if ((path.startsWith("//") && !path.startsWith("///")) || path.startsWith("////")) {
                return uncFilename(path);
            }

            while (path.startsWith("/")) {
                path = path.substring(1);
            }

            // A file URI is filesystem-specific even when it has no leading slash.
            return sanitizeFilesystemPath(path, true);
        }
        return sanitizeFilesystemPath(path, false);
    }

    private String sanitizeFilesystemPath(String path, boolean fileUri) {
        boolean unc = path.startsWith("//");
        boolean drive = DRIVE.matcher(path).find();
        boolean absolute = path.startsWith("/") || drive || fileUri;

        if (unc) {
            return uncFilename(path);
        }

        if (drive) {
            path = path.substring(2);
        }

        path = normalize(path, absolute);

        // Normalization can reveal a drive prefix hidden behind dot segments.
        if (!absolute && DRIVE.matcher(path).find()) {
            return sanitizeFilesystemPath(path, true);
        }

        if (absolute) {
            String known = knownLocation(path);
            return known != null ? known : filenameOnly(path);
        }
        return path;
    }

    private String knownLocation(String path) {
        for (ClasspathLocationRule rule : rules) {
            String result = rule.apply(path);

            if (result != null) {
                return result;
            }
        }
        return null;
    }
}
