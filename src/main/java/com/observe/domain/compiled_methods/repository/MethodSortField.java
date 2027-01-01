package com.observe.domain.compiled_methods.repository;

import com.observe.shared.pagination.SortDirection;

import java.util.Arrays;
import java.util.stream.Collectors;

enum MethodSortField {

    COMPILE_ID("compileId", """
        CASE
            WHEN last_compile_id IS NOT NULL
             AND last_compile_id <> ''
             AND last_compile_id NOT GLOB '*[^0-9]*'
                THEN CAST(last_compile_id AS INTEGER)
            ELSE last_compile_id
        END
        """),
    METHOD("method", "class_signature", "member_name"),
    COMPILER("compiler", """
        CASE last_compiler
            WHEN 'C1' THEN 0
            WHEN 'C2' THEN 1
        END
        """),
    LEVEL("level", """
        CASE last_level
            WHEN 'LEVEL_0' THEN 0
            WHEN 'LEVEL_1' THEN 1
            WHEN 'LEVEL_2' THEN 2
            WHEN 'LEVEL_3' THEN 3
            WHEN 'LEVEL_4' THEN 4
        END
        """),
    IICOUNT("iicount", "last_iicount"),
    COMPILES("compiles", "total_compiles"),
    NATIVE_SIZE("nativeSize", "last_native_size"),
    QUEUED("queued", "last_queued_millis"),
    COMPILE_START("compileStart", "last_compile_start_millis"),
    NMETHOD_EMIT("nmethodEmit", "last_nmethod_emit_millis");

    private final String param;
    private final String[] expressions;

    MethodSortField(String param, String... expressions) {
        this.param = param;
        this.expressions = Arrays.stream(expressions)
            .map(String::strip)
            .toArray(String[]::new);
    }

    static MethodSortField from(String sort) {
        if (sort == null || sort.isBlank()) {
            return null;
        }

        for (MethodSortField field : values()) {
            if (field.param.equals(sort.trim())) {
                return field;
            }
        }

        String allowed = Arrays.stream(values())
            .map(field -> field.param)
            .collect(Collectors.joining(", "));
        throw new IllegalArgumentException("Invalid sort field: " + sort + " (expected one of: " + allowed + ")");
    }

    String orderBy(SortDirection direction) {
        String dir = direction == SortDirection.DESC ? "DESC" : "ASC";
        return Arrays.stream(expressions)
            .map(expression -> "(" + expression + ") " + dir + " NULLS LAST")
            .collect(Collectors.joining(", "));
    }
}
