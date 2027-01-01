package com.observe.domain.compiled_methods.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.compiled_methods.model.CompiledMethodJson;
import com.observe.domain.compiled_methods.model.CompiledMethodsJackson;
import com.observe.shared.pagination.PageRequest;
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
import java.util.function.Consumer;

import static com.observe.domain.compiled_methods.repository.CompiledMethodSQL.*;

public final class CompiledMethodRepository {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionManager transactionManager;

    public CompiledMethodRepository(JdbcTemplate jdbcTemplate, TransactionManager transactionManager) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    public void saveAll(UUID sessionId, Collection<CompiledMethodInfo> methods) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(methods, "methods");

        List<StatementBinder> binders = new ArrayList<>(methods.size());
        for (CompiledMethodInfo method : methods) {
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(method.getMethodId(), "method.methodId");
            Objects.requireNonNull(method.getCreatedAt(), "method.createdAt");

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

    public long countBySessionId(UUID sessionId) {
        Objects.requireNonNull(sessionId, "sessionId");

        Long count = jdbcTemplate.query(
            COUNT_BY_SESSION,
            ps -> ps.setString(1, sessionId.toString()),
            rs -> rs.next() ? rs.getLong(1) : 0L
        );

        return count == null ? 0L : count;
    }

    public Optional<CompiledMethodInfo> findById(UUID sessionId, UUID methodId) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(methodId, "methodId");

        return jdbcTemplate.queryForOptional(
            GET_BY_SESSION_AND_METHOD_ID,
            sessionMethodId(sessionId, methodId),
            this::map
        );
    }

    public List<CompiledMethodInfo> findById(UUID sessionId) {
        Objects.requireNonNull(sessionId, "sessionId");

        return jdbcTemplate.queryForList(
            GET_BY_SESSION,
            sessionMethodId(sessionId),
            this::map
        );
    }

    public List<String> findClassSignatures(UUID sessionId) {
        Objects.requireNonNull(sessionId, "sessionId");

        return jdbcTemplate.queryForList(
            GET_CLASS_SIGNATURES_BY_SESSION,
            sessionMethodId(sessionId),
            rs -> rs.getString("class_signature")
        );
    }

    public int deleteBySessionId(UUID sessionId) {
        Objects.requireNonNull(sessionId, "sessionId");
        return jdbcTemplate.update(DELETE_BY_SESSION, ps -> ps.setString(1, sessionId.toString()));
    }

    public List<CompiledMethodInfo> findMethods(String sessionId, List<String> packageTokens, String search, PageRequest page) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(page, "page");

        List<String> tokens = normalizedTokens(packageTokens);
        boolean hasSearch = search != null && !search.isBlank();
        List<String> params = queryParams(sessionId, tokens, search);
        MethodSortField sortField = MethodSortField.from(page.sort());

        String sql = sortField == null
            ? findBySessionIdSqlPaged(tokens.size(), hasSearch)
            : findBySessionIdSqlPaged(tokens.size(), hasSearch, sortField, page.direction());
        return jdbcTemplate.queryForList(
            sql,
            pagedStringBinder(params, page),
            this::map
        );
    }

    public long countMethods(String sessionId, List<String> packageTokens, String search) {
        Objects.requireNonNull(sessionId, "sessionId");

        List<String> tokens = normalizedTokens(packageTokens);
        boolean hasSearch = search != null && !search.isBlank();
        List<String> params = queryParams(sessionId, tokens, search);

        Long count = jdbcTemplate.query(
            countBySessionIdSql(tokens.size(), hasSearch),
            stringListBinder(params),
            rs -> rs.next() ? rs.getLong(1) : 0L
        );
        return count == null ? 0L : count;
    }

    public List<CompiledMethodInfo> findMethodOptions(String sessionId, String search, PageRequest page) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(page, "page");

        boolean hasSearch = search != null && !search.isBlank();
        List<String> params = queryParams(sessionId, List.of(), search);

        return jdbcTemplate.queryForList(
            findMethodOptionsSqlPaged(hasSearch),
            pagedStringBinder(params, page),
            this::mapMethodOption
        );
    }

    public long countMethodOptions(String sessionId, String search) {
        Objects.requireNonNull(sessionId, "sessionId");

        boolean hasSearch = search != null && !search.isBlank();
        List<String> params = queryParams(sessionId, List.of(), search);

        Long count = jdbcTemplate.query(
            countMethodOptionsSql(hasSearch),
            stringListBinder(params),
            rs -> rs.next() ? rs.getLong(1) : 0L
        );
        return count == null ? 0L : count;
    }

    /**
     * Feeds every compilation entry of the session's methods to {@code consumer}
     * one row at a time, never materializing the session's entries as a list.
     */
    public void forEachCompilationEntry(UUID sessionId, Consumer<CompilationEntry> consumer) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(consumer, "consumer");

        jdbcTemplate.query(GET_COMPILATIONS_BY_SESSION, sessionMethodId(sessionId), rs -> {
            while (rs.next()) {
                for (CompilationEntry entry : CompiledMethodJson.readCompilations(rs.getString("compilations"))) {
                    consumer.accept(entry);
                }
            }
            return null;
        });
    }

    /**
     * Feeds the last emitted compilation (the last entry carrying an nmethod
     * record) of every method of the session that has one to {@code consumer}.
     * Failed attempts after the last emission do not hide it, and methods with
     * no emitted compilation are skipped.
     */
    public void forEachLastEmittedCompilation(UUID sessionId, Consumer<CompilationEntry> consumer) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(consumer, "consumer");

        jdbcTemplate.query(GET_COMPILATIONS_BY_SESSION, sessionMethodId(sessionId), rs -> {
            while (rs.next()) {
                CompilationEntry last = CompiledMethodJson.readLastEmittedCompilation(rs.getString("compilations"));
                if (last != null) {
                    consumer.accept(last);
                }
            }
            return null;
        });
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
            .createdAt(Instant.ofEpochMilli(rs.getLong("created_at")))
            .compilations(CompiledMethodJson.readCompilations(rs.getString("compilations")))
            .build();
    }

    private List<String> normalizedTokens(List<String> packageTokens) {
        return packageTokens == null
            ? List.of()
            : packageTokens.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(token -> !token.isEmpty())
            .toList();
    }

    private StatementBinder insertBinder(UUID sessionId, CompiledMethodInfo method) {
        return ps -> {
            ps.setString(1, sessionId.toString());
            ps.setString(2, method.getMethodId().toString());
            ps.setString(3, method.getClassSignature());
            ps.setString(4, method.getMemberName());
            ps.setString(5, method.getReturnTypeName());
            setParamTypeNames(ps, method.getParamTypeNames());
            ps.setString(7, method.getModifiers());
            ps.setInt(8, method.isConstructor() ? 1 : 0);
            ps.setLong(9, method.getCreatedAt().toEpochMilli());
            ps.setString(10, CompiledMethodJson.writeCompilations(method.getCompilations()));
            setNullableString(ps, 11, method.getLastCompileId());
            setNullableString(ps, 12, method.getLastNmethodCompiler() == null
                ? null : method.getLastNmethodCompiler().name());
            setNullableString(ps, 13, method.getLastLevel() == null
                ? null : method.getLastLevel().name());
            setNullableLong(ps, 14, method.getLastiicount());
            ps.setInt(15, method.getCompilerCountsSum());
            setNullableLong(ps, 16, method.getLastNativeSize());
            setNullableDouble(ps, 17, method.getLastQueuedMillis());
            setNullableDouble(ps, 18, method.getLastCompileStartMillis());
            setNullableDouble(ps, 19, method.getLastCompileEmitMillis());
        };
    }

    private void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    private void setNullableLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIGINT);
        } else {
            ps.setLong(index, value);
        }
    }

    private void setNullableDouble(PreparedStatement ps, int index, Double value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DOUBLE);
        } else {
            ps.setDouble(index, value);
        }
    }

    private void setParamTypeNames(PreparedStatement ps, String[] values) throws SQLException {
        if (values == null) {
            ps.setNull(6, Types.VARCHAR);
            return;
        }

        try {
            ps.setString(6, CompiledMethodsJackson.writeStringArray(values));
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to serialize parameter type names", e);
        }
    }

    private List<String> queryParams(String sessionId, List<String> tokens, String search) {
        List<String> params = new ArrayList<>();
        params.add(sessionId);

        for (String token : tokens) {
            params.add(escapeLike(token) + ".%");
        }

        if (search != null && !search.isBlank()) {
            String pattern = "%" + escapeLike(search.trim()) + "%";
            params.add(pattern);
            params.add(pattern);
        }

        return params;
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String[] readParamTypeNames(String json) {
        if (json == null) {
            return null;
        }

        try {
            return CompiledMethodsJackson.readStringArray(json);
        } catch (JsonProcessingException e) {
            throw new PersistenceException("Failed to deserialize parameter type names", e);
        }
    }

    private StatementBinder sessionMethodId(UUID sessionId) {
        return ps -> ps.setString(1, sessionId.toString());
    }

    private StatementBinder sessionMethodId(UUID sessionId, UUID methodId) {
        return ps -> {
            ps.setString(1, sessionId.toString());
            ps.setString(2, methodId.toString());
        };
    }

    private StatementBinder stringListBinder(List<String> values) {
        return ps -> {
            for (int i = 0; i < values.size(); i++) {
                ps.setString(i + 1, values.get(i));
            }
        };
    }

    private StatementBinder pagedStringBinder(List<String> values, PageRequest page) {
        return ps -> {
            for (int i = 0; i < values.size(); i++) {
                ps.setString(i + 1, values.get(i));
            }
            ps.setInt(values.size() + 1, page.limit());
            ps.setInt(values.size() + 2, page.offset());
        };
    }

    private CompiledMethodInfo mapMethodOption(ResultSet rs) throws SQLException {
        return CompiledMethodInfo.builder()
            .methodId(UUID.fromString(rs.getString("method_id")))
            .memberName(rs.getString("member_name"))
            .classSignature(rs.getString("class_signature"))
            .returnTypeName(rs.getString("return_type_name"))
            .paramTypeNames(readParamTypeNames(rs.getString("param_type_names")))
            .build();
    }
}