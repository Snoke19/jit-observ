package com.observe.server;

import com.observe.domain.codecache.CodeCacheController;
import com.observe.domain.codecache.CodeCacheService;
import com.observe.domain.compiled_methods.CompiledMethodService;
import com.observe.domain.compiled_methods.CompiledMethodsController;
import com.observe.domain.compiled_methods.repository.CompiledMethodRepository;
import com.observe.domain.histogram.SessionHistogramsController;
import com.observe.domain.histogram.SessionHistogramsService;
import com.observe.domain.session.SessionController;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.SessionUploadProcessor;
import com.observe.domain.session.file_store.SessionFileStore;
import com.observe.domain.session.report.SessionReportStore;
import com.observe.domain.session.repository.SessionRepository;
import com.observe.domain.session.serialization.JsonReportSerializer;
import com.observe.domain.workspace.WorkspaceController;
import com.observe.domain.workspace.WorkspaceService;
import com.observe.domain.workspace.repository.WorkspaceRepository;
import com.observe.infrastructure.jitlog.parser.JitLogAnalyzer;
import com.observe.shared.StartupReconciliation;
import com.observe.shared.io.ExclusiveFileLock;
import com.observe.shared.persistence.jdbc.JdbcTemplate;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.SqliteTransactionManager;
import io.javalin.config.RoutesConfig;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

@Slf4j
public final class ApplicationContext {

    private final SessionController sessionController;
    private final CodeCacheController codeCacheController;
    private final CompiledMethodsController compiledMethodsController;
    private final SessionHistogramsController sessionHistogramsController;
    private final WorkspaceController workspaceController;
    private final SessionFileStore sessionFileStore;
    private final ExclusiveFileLock databaseLock;

    public ApplicationContext(Path databasePath, Path storeRoot) throws SQLException, IOException {
        Path database = databasePath.toAbsolutePath().normalize();
        this.databaseLock = ExclusiveFileLock.acquire(database.resolveSibling(database.getFileName() + ".lock"));

        SessionFileStore store = null;
        try {
            SqliteDataSource dataSource = new SqliteDataSource(database);
            dataSource.initialize();
            try (Connection connection = dataSource.openConnection()) {
                LiquibaseMigrator.migrate(connection);
            }

            SqliteTransactionManager transactions = new SqliteTransactionManager(dataSource);
            JdbcTemplate jdbc = new JdbcTemplate(transactions);
            SessionRepository sessionRepository = new SessionRepository(jdbc);
            WorkspaceRepository workspaceRepository = new WorkspaceRepository(jdbc);
            store = SessionFileStore.atPath(storeRoot);
            this.sessionFileStore = store;
            JsonReportSerializer reportSerializer = new JsonReportSerializer();

            reconcile(sessionRepository, store, reportSerializer);

            CompiledMethodRepository compiledMethodRepository = new CompiledMethodRepository(jdbc, transactions);
            SessionReportStore sessionReportStore = new SessionReportStore(store, reportSerializer);
            SessionUploadProcessor uploadProcessor = new SessionUploadProcessor(
                sessionReportStore, sessionRepository, compiledMethodRepository, transactions, JitLogAnalyzer::parse
            );
            SessionService sessionService = new SessionService(
                sessionReportStore, sessionRepository, workspaceRepository, uploadProcessor
            );

            WorkspaceService workspaceService = new WorkspaceService(store, transactions, workspaceRepository);
            CompiledMethodService compiledMethodService = new CompiledMethodService(compiledMethodRepository, sessionRepository);
            SessionHistogramsService sessionHistogramsService = new SessionHistogramsService(sessionService, compiledMethodRepository);
            CodeCacheService codeCacheService = new CodeCacheService(sessionService);

            this.codeCacheController = new CodeCacheController(codeCacheService);
            this.compiledMethodsController = new CompiledMethodsController(compiledMethodService);
            this.sessionHistogramsController = new SessionHistogramsController(sessionHistogramsService);
            this.sessionController = new SessionController(sessionService);
            this.workspaceController = new WorkspaceController(workspaceService);

        } catch (SQLException | IOException | RuntimeException | Error exception) {
            if (store != null) {
                try {
                    store.close();
                } catch (RuntimeException | Error cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
            }
            try {
                databaseLock.close();
            } catch (RuntimeException | Error cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }

    public void close() {
        try {
            sessionFileStore.close();
        } finally {
            databaseLock.close();
        }
    }

    public void registerRoutes(RoutesConfig routes) {
        codeCacheController.register(routes);
        compiledMethodsController.register(routes);
        sessionController.register(routes);
        workspaceController.register(routes);
        sessionHistogramsController.register(routes);
    }

    private static void reconcile(SessionRepository sessions, SessionFileStore store, JsonReportSerializer serializer) {
        try {
            new StartupReconciliation(sessions, store, serializer).run();
        } catch (RuntimeException e) {
            log.error("Startup reconciliation failed; server continues with unreconciled state", e);
        }
    }
}