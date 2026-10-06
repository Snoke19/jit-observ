package com.observe.analysis.parser;

import java.util.Map;

/**
 * Readers for the attribute maps kept on every typed record, plus the name
 * shortener used throughout the report.
 *
 * <p>HotSpot writes numbers in several shapes - {@code cnt='18772.000000'},
 * {@code stamp='0.280'}, {@code count='1'} - so each reader is deliberately
 * forgiving and answers with a default rather than throwing.
 */
public final class Attrs {

    private Attrs() {
    }

    public static String shortName(String fqn) {
        if (fqn == null) return "?";
        int paren = fqn.indexOf('(');

        String head = paren >= 0 ? fqn.substring(0, paren) : fqn;
        String sig = paren >= 0 ? fqn.substring(paren) : "";

        int cut = Math.max(head.lastIndexOf('/'), head.lastIndexOf('.'));
        if (cut < 0) return head + sig;

        String before = head.substring(0, cut);

        int prev = Math.max(before.lastIndexOf('/'), before.lastIndexOf('.'));
        String cls = prev >= 0 ? before.substring(prev + 1) : before;

        return cls + "." + head.substring(cut + 1) + sig;
    }

    /**
     * Returns the attribute, or {@code null} when it is absent or an empty string.
     * The only reader in this class that already returns a nullable type; every other
     * type has a primitive variant and an explicit {@code OrNull} variant.
     */
    public static String asString(Map<String, String> attrs, String key) {
        if (attrs == null) return null;
        String v = attrs.get(key);
        return v == null || v.isEmpty() ? null : v;
    }

    public static int asInt(Map<String, String> attrs, String key) {
        return (int) asLong(attrs, key);
    }

    public static long asLong(Map<String, String> attrs, String key) {
        String v = asString(attrs, key);
        if (v == null) return 0L;

        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            try {
                return (long) Double.parseDouble(v.trim());
            } catch (NumberFormatException e2) {
                return 0L;
            }
        }
    }

    public static double asDouble(Map<String, String> attrs, String key) {
        String v = asString(attrs, key);
        if (v == null) return 0d;

        try {
            return Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            return 0d;
        }
    }

    public static boolean asBoolean(Map<String, String> attrs, String key) {
        String v = asString(attrs, key);
        return "1".equals(v) || "true".equalsIgnoreCase(v);
    }

    /**
     * Returns bci, or null when the attribute is absent.
     */
    public static Integer asIntOrNull(Map<String, String> attrs, String key) {
        String v = asString(attrs, key);
        if (v == null) return null;

        try {
            return Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
