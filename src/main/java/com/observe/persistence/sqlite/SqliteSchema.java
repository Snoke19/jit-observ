package com.observe.persistence.sqlite;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
public final class SqliteSchema {

    private static final String SCHEMA_RESOURCE = "/db/schema.sql";

    private SqliteSchema() {
    }

    public static void initialize(Connection connection) throws SQLException {
        Objects.requireNonNull(connection, "connection");

        List<String> statements = loadStatements();
        log.debug("Applying schema from {} ({} statements)", SCHEMA_RESOURCE, statements.size());

        try (Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }

        log.debug("Schema applied");
    }

    private static List<String> loadStatements() {
        String content = readResource();
        return splitStatements(content);
    }

    private static String readResource() {
        try (InputStream in = SqliteSchema.class.getResourceAsStream(SqliteSchema.SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Schema resource not found on classpath: " + SqliteSchema.SCHEMA_RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read schema resource: " + SqliteSchema.SCHEMA_RESOURCE, e);
        }
    }

    private static List<String> splitStatements(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String rawLine : script.split("\\R")) {
            String line = stripLineComment(rawLine).strip();
            if (line.isEmpty()) continue;

            current.append(line).append('\n');

            if (line.endsWith(";")) {
                String stmt = current.toString().strip();
                statements.add(stmt.substring(0, stmt.length() - 1).strip());
                current.setLength(0);
            }
        }

        String leftover = current.toString().strip();
        if (!leftover.isEmpty()) {
            statements.add(leftover);
        }
        return statements;
    }

    private static String stripLineComment(String line) {
        int idx = line.indexOf("--");
        return idx >= 0 ? line.substring(0, idx) : line;
    }
}
