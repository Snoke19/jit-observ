package com.observe.system;

import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.workspace.file_store.WorkspaceFileStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HealthService checks")
class HealthServiceTest {

    @TempDir
    private Path tempDir;

    private JdbcTemplate workingJdbc() throws Exception {
        SqliteDataSource dataSource = new SqliteDataSource(tempDir.resolve("test.db"));
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }
        return new JdbcTemplate(dataSource);
    }

    @Test
    void test_reports_up_when_dependencies_are_usable() throws Exception {
        WorkspaceFileStore store = WorkspaceFileStore.atPath(tempDir.resolve("store"));

        HealthResponse response = new HealthService(workingJdbc(), store).check();

        assertThat(response).isEqualTo(new HealthResponse("UP", "UP", "UP"));
    }

    @Test
    void test_reports_database_down_when_unreachable() throws Exception {
        SqliteDataSource broken = new SqliteDataSource(tempDir.resolve("missing-dir").resolve("test.db"));
        WorkspaceFileStore store = WorkspaceFileStore.atPath(tempDir.resolve("store"));

        HealthResponse response = new HealthService(new JdbcTemplate(broken), store).check();

        assertThat(response).isEqualTo(new HealthResponse("DOWN", "DOWN", "UP"));
    }

    @Test
    void test_reports_database_down_when_database_file_is_deleted() throws Exception {
        JdbcTemplate jdbc = workingJdbc();
        Files.delete(tempDir.resolve("test.db"));
        WorkspaceFileStore store = WorkspaceFileStore.atPath(tempDir.resolve("store"));

        HealthResponse response = new HealthService(jdbc, store).check();

        assertThat(response).isEqualTo(new HealthResponse("DOWN", "DOWN", "UP"));
    }

    @Test
    void test_reports_storage_down_when_root_is_gone() throws Exception {
        Path root = tempDir.resolve("store");
        WorkspaceFileStore store = WorkspaceFileStore.atPath(root);
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) {
                }
            });
        }

        HealthResponse response = new HealthService(workingJdbc(), store).check();

        assertThat(response).isEqualTo(new HealthResponse("DOWN", "UP", "DOWN"));
    }
}
