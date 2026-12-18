package com.observe.domain.compiled_methods.repository;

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
            bytecode_size_bytes,
            bytecode_instruction_count,
            exception_handler_count,
            line_table_entry_count,
            first_source_line,
            last_source_line,
            created_at
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
        bytecode_size_bytes,
        bytecode_instruction_count,
        exception_handler_count,
        line_table_entry_count,
        first_source_line,
        last_source_line,
        created_at
        """;
    static final String GET_BY_SESSION_AND_METHOD_ID = """
        SELECT %s
        FROM compiled_methods
        WHERE session_id = ? AND method_id = ?
        """.formatted(COLUMNS);

    private CompiledMethodSQL() {
    }

    static String findBySessionIdSql(int packageTokenCount, boolean hasSearch) {
        StringBuilder sql = new StringBuilder("SELECT ")
            .append(COLUMNS)
            .append(" FROM compiled_methods WHERE session_id = ?");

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

        sql.append(" ORDER BY created_at DESC, method_id");
        return sql.toString();
    }
}
