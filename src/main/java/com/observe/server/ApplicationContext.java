package com.observe.server;

import com.observe.session.SessionController;
import com.observe.session.SessionService;
import com.observe.session.repository.SessionRepository;
import com.observe.shared.StartupReconciliation;
import com.observe.shared.io.ExclusiveFileLock;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.system.HealthController;
import com.observe.system.HealthService;
import com.observe.workspace.WorkspaceController;
import com.observe.workspace.WorkspaceService;
import com.observe.workspace.file_store.WorkspaceFileStore;
import com.observe.workspace.file_store.serialization.JavaReportSerializer;
import com.observe.workspace.repository.WorkspaceRepository;
import io.javalin.config.RoutesConfig;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

@Slf4j
public final class ApplicationContext {

    private final SessionController sessionController;
    private final WorkspaceController workspaceController;
    private final HealthController healthController;
    private final WorkspaceFileStore workspaceFileStore;
    private final ExclusiveFileLock databaseLock;

    public ApplicationContext(Path databasePath, Path storeRoot) throws SQLException, IOException {
        Path database = databasePath.toAbsolutePath().normalize();
        this.databaseLock = ExclusiveFileLock.acquire(
            database.resolveSibling(database.getFileName() + ".lock"));

        WorkspaceFileStore store = null;
        try {
            SqliteDataSource dataSource = new SqliteDataSource(database);
            dataSource.initialize();
            try (Connection connection = dataSource.openConnection()) {
                LiquibaseMigrator.migrate(connection);
            }

            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            SessionRepository sessionRepository = new SessionRepository(jdbc);
            WorkspaceRepository workspaceRepository = new WorkspaceRepository(jdbc, sessionRepository);
            store = WorkspaceFileStore.atPath(storeRoot);
            this.workspaceFileStore = store;
            JavaReportSerializer reportSerializer = new JavaReportSerializer();

            reconcile(sessionRepository, store, reportSerializer);

            SessionService sessionService = new SessionService(
                    reportSerializer,
                    sessionRepository,
                    store,
                    workspaceRepository
            );
            WorkspaceService workspaceService = new WorkspaceService(workspaceRepository, store);

            this.sessionController = new SessionController(sessionService);
            this.workspaceController = new WorkspaceController(workspaceService);
            this.healthController = new HealthController(new HealthService(jdbc, store));
        } catch (SQLException | IOException | RuntimeException exception) {
            if (store != null) {
                store.close();
            }
            databaseLock.close();
            throw exception;
        }
    }

    public void close() {
        try {
            workspaceFileStore.close();
        } finally {
            databaseLock.close();
        }
    }

    public void registerRoutes(RoutesConfig routes) {
        sessionController.register(routes);
        workspaceController.register(routes);
        healthController.register(routes);
    }

    private static void reconcile(SessionRepository sessions, WorkspaceFileStore store, JavaReportSerializer serializer) {
        try {
            new StartupReconciliation(sessions, store, serializer).run();
        } catch (RuntimeException e) {
            log.error("Startup reconciliation failed; server continues with unreconciled state", e);
        }
    }
}