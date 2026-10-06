package com.observe;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.observe.session.SessionController;
import com.observe.session.SessionRepository;
import com.observe.session.SessionService;
import com.observe.session.StartupReconciliation;
import com.observe.session.serialization.ProtobufReportSerializer;
import com.observe.shared.persistence.sqlite.LiquibaseMigrator;
import com.observe.shared.persistence.sqlite.SqliteDataSource;
import com.observe.shared.persistence.sqlite.statement.JdbcTemplate;
import com.observe.shared.web.ApiErrors;
import com.observe.workspace.WorkspaceController;
import com.observe.workspace.WorkspaceRepository;
import com.observe.workspace.WorkspaceService;
import com.observe.workspace.WorkspaceStore;
import io.javalin.Javalin;
import io.javalin.config.SizeUnit;
import io.javalin.json.JavalinJackson;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.bridge.SLF4JBridgeHandler;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

@Slf4j
public final class ApiServer {

    private static final int DEFAULT_PORT = 8080;

    /**
     * All interfaces, so the server is reachable from outside its own container.
     */
    private static final String HOST = "0.0.0.0";

    /**
     * Maximum size of a single HTTP request.
     */
    private static final long MAX_REQUEST_BYTES = 256L * 1024 * 1024;

    private final Javalin app;

    public ApiServer() throws SQLException, IOException {

        SqliteDataSource dataSource = new SqliteDataSource(Path.of("data", "jit-observ.db"));
        dataSource.initialize();
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        SessionRepository sessionRepository = new SessionRepository(jdbc);
        WorkspaceRepository workspaceRepository = new WorkspaceRepository(jdbc, sessionRepository);

        WorkspaceStore workspaceStore = WorkspaceStore.atPath(Path.of("data", "workspaces"));

        ProtobufReportSerializer reportSerializer = new ProtobufReportSerializer();

        SessionService sessionService = new SessionService(
            workspaceStore,
            sessionRepository,
            workspaceRepository,
            reportSerializer
        );

        WorkspaceService workspaceService = new WorkspaceService(workspaceRepository, workspaceStore);

        try {
            new StartupReconciliation(sessionRepository, workspaceStore, reportSerializer).run();
        } catch (RuntimeException e) {
            log.error("Startup reconciliation failed; server continues with unreconciled state", e);
        }
        SessionController sessionController = new SessionController(sessionService);
        WorkspaceController workspaceController = new WorkspaceController(workspaceService);

        this.app = Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson(
                new com.fasterxml.jackson.databind.ObjectMapper()
                    .registerModule(new JavaTimeModule())
                    .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS),
                false
            ));
            config.http.maxRequestSize = MAX_REQUEST_BYTES;
            config.jetty.multipartConfig.cacheDirectory(System.getProperty("java.io.tmpdir"));
            config.jetty.multipartConfig.maxFileSize(100, SizeUnit.MB);
            config.jetty.multipartConfig.maxInMemoryFileSize(10, SizeUnit.MB);
            config.jetty.multipartConfig.maxTotalRequestSize(100, SizeUnit.MB);

            sessionController.register(config.routes);
            workspaceController.register(config.routes);
            ApiErrors.register(config.routes);
        });
    }

    public void start(int port) {
        app.start(HOST, port);
        log.info("JIT Observatory API listening on http://localhost:{} (bound to {})", port, HOST);
    }

    public void stop() {
        app.stop();
    }

    public static void main(String[] args) throws SQLException, IOException {
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();

        int port = resolvePort(args);
        ApiServer server = new ApiServer();
        server.start(port);

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "api-shutdown"));
    }

    private static int resolvePort(String[] args) {
        if (args.length == 0) return DEFAULT_PORT;

        try {
            int port = Integer.parseInt(args[0]);
            if (port < 1 || port > 65535) throw new NumberFormatException(args[0]);
            return port;
        } catch (NumberFormatException e) {
            log.error("Not a valid port: {}", args[0]);
            System.exit(2);
            return DEFAULT_PORT;
        }
    }
}