package com.observe.infrastructure.jitlog.jit_props;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Splits a JVM classpath string into individual entries. Handles both
 * {@code ;}-separated (Windows) and {@code :}-separated (Unix) class paths,
 * and does not split on a ':' that is part of a Windows drive prefix
 * ({@code C:\} or {@code C:/}). Blank entries are dropped, duplicates are
 * skipped keeping the first occurrence, and insertion order is preserved.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class JvmClassPathEntries {

    static Set<String> classPathEntries(String value) {
        Set<String> entries = new LinkedHashSet<>();
        if (value != null) {
            splitPath(value, detectSeparator(value), entries);
        }
        return Collections.unmodifiableSet(entries);
    }

    private static String detectSeparator(String value) {
        if (value.indexOf(';') >= 0) {
            return ";";
        }
        return ":";
    }

    private static void splitPath(String value, String separator, Set<String> entries) {
        int start = 0;
        int i = 0;
        while (i <= value.length() - separator.length()) {
            if (value.startsWith(separator, i)
                && !(":".equals(separator) && isWindowsDriveColon(value, i))) {
                addEntry(value.substring(start, i), entries);
                i += separator.length();
                start = i;
            } else {
                i++;
            }
        }
        addEntry(value.substring(start), entries);
    }

    /**
     * A ':' that is part of a Windows drive prefix ({@code C:\} or {@code C:/})
     * is not a classpath separator.
     */
    private static boolean isWindowsDriveColon(String value, int index) {
        if (index + 1 >= value.length()) {
            return false;
        }
        char next = value.charAt(index + 1);
        if (next != '\\' && next != '/') {
            return false;
        }
        if (index == 1) {
            return Character.isLetter(value.charAt(0));
        }
        return index >= 2
            && Character.isLetter(value.charAt(index - 1))
            && value.charAt(index - 2) == ':';
    }

    private static void addEntry(String rawEntry, Set<String> entries) {
        String entry = rawEntry.trim();
        if (!entry.isEmpty()) {
            entries.add(entry);
        }
    }
}
