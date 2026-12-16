package com.observe.domain.analysis.report.parserinfo;

import com.chrisnewland.jitwatch.model.NumberedLine;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HotSpotHeaderExtractor {

    private static final Pattern RELEASE = Pattern.compile("<release>\\s*(.*?)</release>", Pattern.DOTALL);

    private static final String VM_VERSION_OPEN = "<vm_version";
    private static final String VM_VERSION_CLOSE = "</vm_version>";
    private static final String PROPERTIES_OPEN = "<properties";
    private static final String PROPERTIES_CLOSE = "</properties";
    private static final String CLASS_PATH_PREFIX = "java.class.path=";

    private static final char UNIX_SEPARATOR = ':';
    private static final char WINDOWS_SEPARATOR = ';';

    public static String extractVmVersion(List<NumberedLine> headerLines) {
        String block = firstBlock(headerLines);
        if (block == null) {
            return null;
        }

        Matcher rel = RELEASE.matcher(block);
        if (!rel.find()) {
            return null;
        }

        String value = rel.group(1).replaceAll("\\s+", " ").trim();
        return value.isEmpty() ? null : value;
    }

    public static List<String> extractHeaderClasspath(List<NumberedLine> headerLines) {
        Set<String> locations = new LinkedHashSet<>();

        if (headerLines != null) {
            boolean inProperties = false;

            for (NumberedLine nl : headerLines) {
                if (nl == null || nl.getLine() == null) {
                    continue;
                }
                String trimmed = nl.getLine().trim();

                if (isTag(trimmed, PROPERTIES_OPEN)) {
                    inProperties = true;
                } else if (isTag(trimmed, PROPERTIES_CLOSE)) {
                    inProperties = false;
                } else if (inProperties && trimmed.startsWith(CLASS_PATH_PREFIX)) {
                    addClasspathEntries(locations, trimmed.substring(CLASS_PATH_PREFIX.length()));
                }
            }
        }

        return new ArrayList<>(locations);
    }

    /**
     * Copies only the lines of the first {@code openTag .. closeTag} block, so a log
     * without a {@code <tty>} marker (every line counts as header) is never copied
     * whole. Returns null when the block never closes.
     */
    private static String firstBlock(List<NumberedLine> lines) {
        if (lines == null) {
            return null;
        }

        StringBuilder block = null;

        for (NumberedLine nl : lines) {
            if (nl == null || nl.getLine() == null) {
                continue;
            }
            String trimmed = nl.getLine().trim();

            if (block == null) {
                if (!trimmed.startsWith(HotSpotHeaderExtractor.VM_VERSION_OPEN)) {
                    continue;
                }
                block = new StringBuilder();
            }

            block.append(nl.getLine()).append('\n');

            if (trimmed.contains(HotSpotHeaderExtractor.VM_VERSION_CLOSE)) {
                return block.toString();
            }
        }

        return null;
    }

    /**
     * Matches a line that is exactly the tag, optionally with attributes, so
     * {@code <propertiesExtra>} neither opens nor closes the block.
     */
    private static boolean isTag(String trimmed, String tag) {
        return trimmed.startsWith(tag + ">") || trimmed.startsWith(tag + " ");
    }

    private static void addClasspathEntries(Set<String> locations, String raw) {
        if (raw.isBlank()) {
            return;
        }
        char separator = raw.indexOf(WINDOWS_SEPARATOR) >= 0 ? WINDOWS_SEPARATOR : UNIX_SEPARATOR;
        for (String part : splitClasspathEntries(raw, separator)) {
            String entry = part.trim();
            if (!entry.isEmpty() && !".".equals(entry)) {
                locations.add(entry);
            }
        }
    }

    /**
     * Splits on the given separator, except for a ':' that is part of a
     * Windows drive prefix ({@code C:\} or {@code C:/}) — the only case where
     * ':' legitimately appears inside a single entry.
     */
    private static List<String> splitClasspathEntries(String raw, char separator) {
        List<String> entries = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < raw.length(); i++) {
            if (raw.charAt(i) == separator && !isWindowsDriveColon(raw, i)) {
                entries.add(raw.substring(start, i));
                start = i + 1;
            }
        }
        entries.add(raw.substring(start));
        return entries;
    }

    private static boolean isWindowsDriveColon(String value, int index) {
        if (value.charAt(index) != UNIX_SEPARATOR || index + 1 >= value.length()) {
            return false;
        }
        char next = value.charAt(index + 1);
        if (next != '\\' && next != '/') {
            return false;
        }
        if (index == 1) {
            return Character.isLetter(value.charAt(0));
        }
        return Character.isLetter(value.charAt(index - 1))
            && value.charAt(index - 2) == UNIX_SEPARATOR;
    }
}
