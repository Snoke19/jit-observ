package com.observe.domain.compiled_methods.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.shared.persistence.PersistenceException;
import com.observe.shared.persistence.PersistenceUnexpectedResultException;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.jdbc.StatementBinder;
import com.observe.shared.transaction.TransactionManager;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.*;

import static com.observe.domain.compiled_methods.repository.CompiledMethodSQL.*;

public final class CompiledMethodRepository {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final JdbcTemplate jdbcTemplate;
    private final TransactionManager transactionManager;

    public CompiledMethodRepository(JdbcTemplate jdbcTemplate, TransactionManager transactionManager) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    private static StatementBinder sessionMethodId(UUID sessionId, UUID methodId) {
        return ps -> {
            ps.setString(1, sessionId.toString());
            ps.setString(2, methodId.toString());
        };
    }

    private static StatementBinder stringListBinder(List<String> values) {
        return ps -> {
            for (int i = 0; i < values.size(); i++) {
                ps.setString(i + 1, values.get(i));
            }
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static void validateForSave(CompiledMethodInfo method) {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(method.getMethodId(), "method.methodId");
        Objects.requireNonNull(method.getCreatedAt(), "method.createdAt");
    }

    private static StatementBinder insertBinder(UUID sessionId, CompiledMethodInfo method) {
        return ps -> {
            ps.setString(1, sessionId.toString());
            ps.setString(2, method.getMethodId().toString());
            ps.setString(3, method.getClassSignature());
            ps.setString(4, method.getMemberName());
            ps.setString(5, method.getReturnTypeName());
            setParamTypeNames(ps, method.getParamTypeNames());
            ps.setString(7, method.getModifiers());
            ps.setInt(8, method.isConstructor() ? 1 : 0);
            setInteger(ps, 9, method.getBytecodeSizeBytes());
            setInteger(ps, 10, method.getBytecodeInstructionCount());
            setInteger(ps, 11, method.getExceptionHandlerCount());
            setInteger(ps, 12, method.getLineTableEntryCount());
            setInteger(ps, 13, method.getFirstSourceLine());
            setInteger(ps, 14, method.getLastSourceLine());
            ps.setLong(15, method.getCreatedAt().toEpochMilli());
        };
    }

    private static void setParamTypeNames(PreparedStatement ps, String[] values) throws SQLException {
        String json = writeParamTypeNames(values);
        if (json == null) {
            ps.setNull(6, Types.VARCHAR);
        } else {
            ps.setString(6, json);
        }
    }

    private static void setInteger(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static String writeParamTypeNames(String[] values) {
        if (values == null) {
            return null;
        }

        try {
            return OBJECT_MAPPER.writeValueAsString(values);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to serialize parameter type names", e);
        }
    }

    private static Integer getInteger(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static String[] readParamTypeNames(String json) {
        if (json == null) {
            return null;
        }

        try {
            return OBJECT_MAPPER.readValue(json, String[].class);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to deserialize parameter type names", e);
        }
    }

    public void saveAll(UUID sessionId, Collection<CompiledMethodInfo> methods) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(methods, "methods");

        List<StatementBinder> binders = new ArrayList<>(methods.size());
        for (CompiledMethodInfo method : methods) {
            validateForSave(method);
            binders.add(insertBinder(sessionId, method));
        }

        if (binders.isEmpty()) {
            return;
        }

        transactionManager.executeWithoutResult(() -> {
            int[] affected = jdbcTemplate.batchUpdate(INSERT, binders);
            for (int count : affected) {
                if (count != 1) {
                    throw new PersistenceUnexpectedResultException("Expected to insert 1 compiled method row, but affected " + count);
                }
            }
        });
    }

    public List<CompiledMethodInfo> findBySessionId(UUID sessionId, List<String> packageTokens, String search) {
        Objects.requireNonNull(sessionId, "sessionId");

        List<String> tokens = packageTokens == null
            ? List.of()
            : packageTokens.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(token -> !token.isEmpty())
            .toList();

        List<String> params = new ArrayList<>();
        params.add(sessionId.toString());

        for (String token : tokens) {
            params.add(escapeLike(token) + ".%");
        }

        boolean hasSearch = search != null && !search.isBlank();
        if (hasSearch) {
            String pattern = "%" + escapeLike(search.trim()) + "%";
            params.add(pattern);
            params.add(pattern);
        }

        return jdbcTemplate.queryForList(
            findBySessionIdSql(tokens.size(), hasSearch),
            stringListBinder(params),
            this::map
        );
    }

    public Optional<CompiledMethodInfo> findBySessionIdAndMethodId(UUID sessionId, UUID methodId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(methodId, "methodId");

        return jdbcTemplate.queryForOptional(GET_BY_SESSION_AND_METHOD_ID, sessionMethodId(sessionId, methodId), this::map);
    }

    private CompiledMethodInfo map(ResultSet rs) throws SQLException {
        return CompiledMethodInfo.builder()
            .methodId(UUID.fromString(rs.getString("method_id")))
            .sessionId(UUID.fromString(rs.getString("session_id")))
            .classSignature(rs.getString("class_signature"))
            .memberName(rs.getString("member_name"))
            .returnTypeName(rs.getString("return_type_name"))
            .paramTypeNames(readParamTypeNames(rs.getString("param_type_names")))
            .modifiers(rs.getString("modifiers"))
            .constructor(rs.getInt("constructor") != 0)
            .bytecodeSizeBytes(getInteger(rs, "bytecode_size_bytes"))
            .bytecodeInstructionCount(getInteger(rs, "bytecode_instruction_count"))
            .exceptionHandlerCount(getInteger(rs, "exception_handler_count"))
            .lineTableEntryCount(getInteger(rs, "line_table_entry_count"))
            .firstSourceLine(getInteger(rs, "first_source_line"))
            .lastSourceLine(getInteger(rs, "last_source_line"))
            .createdAt(Instant.ofEpochMilli(rs.getLong("created_at")))
            .build();
    }
}
