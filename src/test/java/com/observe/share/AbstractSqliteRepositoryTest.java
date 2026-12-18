package com.observe.share;

import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.SqliteTransactionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class AbstractSqliteRepositoryTest {

    @TempDir
    protected Path tempDir;

    protected JdbcTemplate jdbcTemplate;
    protected SqliteTransactionManager transactionManager;

    @BeforeEach
    protected void setUpDatabase() throws SQLException, IOException {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));

        try (Connection connection = dataSource.openConnection()) {
            executeSqlScript(connection, "/db/schema.sql");
        }

        transactionManager = new SqliteTransactionManager(dataSource);
        jdbcTemplate = new JdbcTemplate(transactionManager);
    }

    private void executeSqlScript(Connection connection, String resourcePath) throws IOException, SQLException {

        try (InputStream input = getClass().getResourceAsStream(resourcePath)) {
            if (input == null) {
                throw new IllegalStateException(
                    "SQL script not found: " + resourcePath
                );
            }

            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            try (Statement statement = connection.createStatement()) {
                for (String query : sql.split(";")) {
                    if (!query.isBlank()) {
                        statement.execute(query);
                    }
                }
            }
        }
    }
}
