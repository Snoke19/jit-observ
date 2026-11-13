package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.Tag;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.Locale;

@Data
public final class TagValues implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private TagValues() {
    }

    public static String string(Tag tag, String attribute) {
        if (tag == null) {
            return null;
        }
        String value = tag.getAttributes().get(attribute);
        return value == null || value.isEmpty() ? null : value;
    }

    public static Integer integer(Tag tag, String attribute) {
        String value = string(tag, attribute);
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public static Long longValue(Tag tag, String attribute) {
        String value = string(tag, attribute);
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public static Boolean bool(Tag tag, String attribute) {
        String value = string(tag, attribute);
        if (value == null) {
            return null;
        }
        if ("1".equals(value) || "true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("0".equals(value) || "false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        return null;
    }

    public static Double stampSeconds(Tag tag) {
        if (tag == null) {
            return null;
        }
        String completed = string(tag, "stamp_completed");
        String plain = string(tag, "stamp");
        String value = completed != null ? completed : plain;
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }
}
