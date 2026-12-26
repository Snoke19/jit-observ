package com.observe.domain.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.NumberedLine;
import com.observe.domain.jitlog.extract.LogClasspathExtractor;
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

    public static String extractVmVersion(List<NumberedLine> headerLines) {
        String block = firstBlock(headerLines);
        if (block == null) return null;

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

        LogClasspathExtractor.classPathEntries(raw).stream()
            .filter(entry -> !".".equals(entry))
            .forEach(locations::add);
    }
}
