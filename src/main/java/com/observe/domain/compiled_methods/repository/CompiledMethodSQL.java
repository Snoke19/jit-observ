package com.observe.domain.compiled_methods.repository;

import com.observe.shared.pagination.SortDirection;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class CompiledMethodSQL {

    static final String INSERT = """
        INSERT INTO compiled_methods (
            session_id,
            method_id,
            class_signature,
            member_name,
            return_type_name,
            param_type_names,
            modifiers,
            constructor,
            created_at,
            compilations,
            last_compile_id,
            last_compiler,
            last_level,
            last_iicount,
            total_compiles,
            last_native_size,
            last_queued_millis,
            last_compile_start_millis,
            last_nmethod_emit_millis
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

    static final String COUNT_BY_SESSION = """
        SELECT COUNT(*)
        FROM compiled_methods
        WHERE session_id = ?
        """;

    static final String DELETE_BY_SESSION = """
        DELETE FROM compiled_methods
        WHERE session_id = ?
        """;

    private static final String COLUMNS = """
        method_id,
        session_id,
        class_signature,
        member_name,
        return_type_name,
        param_type_names,
        modifiers,
        constructor,
        created_at,
        compilations
        """;

    static final String GET_BY_SESSION_AND_METHOD_ID = """
        SELECT %s
        FROM compiled_methods
        WHERE session_id = ? AND method_id = ?
        """.formatted(COLUMNS);

    static final String GET_BY_SESSION = """
        SELECT %s
        FROM compiled_methods
        WHERE session_id = ?
        """.formatted(COLUMNS);

    static final String GET_COMPILATIONS_BY_SESSION = """
        SELECT compilations
        FROM compiled_methods
        WHERE session_id = ?
        """;

    static final String GET_CLASS_SIGNATURES_BY_SESSION = """
        SELECT class_signature
        FROM compiled_methods
        WHERE session_id = ? AND class_signature IS NOT NULL
        """;

    static String findBySessionIdSqlPaged(int packageTokenCount, boolean hasSearch) {
        return findBySessionIdSqlPaged(packageTokenCount, hasSearch, null, SortDirection.ASC);
    }

    static String findBySessionIdSqlPaged(int packageTokenCount,
                                          boolean hasSearch,
                                          MethodSortField sortField,
                                          SortDirection direction) {
        StringBuilder sql = new StringBuilder("SELECT ")
            .append(COLUMNS)
            .append(" FROM compiled_methods WHERE session_id = ?");
        appendFilters(sql, packageTokenCount, hasSearch);
        sql.append(" ORDER BY ");
        if (sortField != null) {
            sql.append(sortField.orderBy(direction)).append(", ");
        }
        sql.append("class_signature, member_name, method_id LIMIT ? OFFSET ?");
        return sql.toString();
    }

    static void appendFilters(StringBuilder sql, int packageTokenCount, boolean hasSearch) {
        if (packageTokenCount > 0) {
            sql.append(" AND (");
            for (int i = 0; i < packageTokenCount; i++) {
                if (i > 0) sql.append(" OR ");
                sql.append("class_signature LIKE ? ESCAPE '\\'");
            }
            sql.append(")");
        }
        if (hasSearch) {
            sql.append(" AND (member_name LIKE ? ESCAPE '\\' OR class_signature LIKE ? ESCAPE '\\')");
        }
    }

    static String countBySessionIdSql(int packageTokenCount, boolean hasSearch) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM compiled_methods WHERE session_id = ?");
        appendFilters(sql, packageTokenCount, hasSearch);
        return sql.toString();
    }

    private static final String METHOD_OPTION_COLUMNS = """
        method_id,
        class_signature,
        member_name,
        return_type_name,
        param_type_names
        """;

    static String findMethodOptionsSqlPaged(boolean hasSearch) {
        StringBuilder sql = new StringBuilder("SELECT ")
            .append(METHOD_OPTION_COLUMNS)
            .append(" FROM compiled_methods WHERE session_id = ?");
        appendFilters(sql, 0, hasSearch);
        sql.append(" ORDER BY class_signature, member_name, method_id");
        sql.append(" LIMIT ? OFFSET ?");
        return sql.toString();
    }

    static String countMethodOptionsSql(boolean hasSearch) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM compiled_methods WHERE session_id = ?");
        appendFilters(sql, 0, hasSearch);
        return sql.toString();
    }
}
