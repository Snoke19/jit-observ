package com.observe.domain.compiled_methods.mapper;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SimpleTypeNames {

    private static final Pattern QUALIFIED_NAME = Pattern.compile("([A-Za-z_$][A-Za-z0-9_$]*\\.)+([A-Za-z_$][A-Za-z0-9_$]*)");

    public static String simple(String typeName) {
        if (typeName == null || typeName.isEmpty()) return typeName;

        return QUALIFIED_NAME.matcher(typeName).replaceAll("$2");
    }

    public static String[] simpleAll(String[] typeNames) {
        if (typeNames == null) return null;

        String[] result = new String[typeNames.length];

        for (int i = 0; i < typeNames.length; i++) {
            result[i] = simple(typeNames[i]);
        }

        return result;
    }
}
