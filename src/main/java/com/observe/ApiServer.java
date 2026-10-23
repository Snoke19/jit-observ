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
import com.observe.shared.web.RequestCorrelation;
import com.observe.system.HealthController;
import com.observe.system.HealthService;
import com.observe.workspace.WorkspaceController;
import com.observe.workspace.WorkspaceRepository;
import com.observe.workspace.WorkspaceService;
import com.observe.workspace.WorkspaceStore;
import io.javalin.Javalin;
import io.javalin.config.SizeUnit;
import io.javalin.http.HttpStatus;
import io.javalin.json.JavalinJackson;
import io.javalin.plugin.bundled.CorsPlugin;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.bridge.SLF4JBridgeHandler;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

@Slf4j
public final class ApiServer {

    private static final int DEFAULT_PORT = 8080;

    /**
     * Loopback only: a local developer tool must not listen on all interfaces
     * unless the operator explicitly asks for it (see {@code host} argument).
     */
    private static final String DEFAULT_HOST = "127.0.0.1";

    /**
     * Maximum size of a single HTTP request.
     */
    private static final long MAX_REQUEST_BYTES = 256L * 1024 * 1024;

    /**
     * Comma-separated browser origins allowed to call the API. Override with
     * {@code -Djit.observ.cors.allowed-origins=...} or
     * {@code JIT_OBSERV_CORS_ALLOWED_ORIGINS}.
     */
    private static final String CORS_ORIGINS_PROPERTY = "jit.observ.cors.allowed-origins";
    private static final String CORS_ORIGINS_ENV = "JIT_OBSERV_CORS_ALLOWED_ORIGINS";
    private static final List<String> DEFAULT_CORS_ORIGINS =
        List.of("http://localhost:5173", "http://127.0.0.1:5173");

    private final Javalin app;

    public ApiServer() throws SQLException, IOException {
        this(Path.of("data", "jit-observ.db"), Path.of("data", "workspaces"));
    }

    public ApiServer(Path databasePath, Path storeRoot) throws SQLException, IOException {

        SqliteDataSource dataSource = new SqliteDataSource(databasePath);
        dataSource.initialize();
        try (Connection connection = dataSource.openConnection()) {
            LiquibaseMigrator.migrate(connection);
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        SessionRepository sessionRepository = new SessionRepository(jdbc);
        WorkspaceRepository workspaceRepository = new WorkspaceRepository(jdbc, sessionRepository);

        WorkspaceStore workspaceStore = WorkspaceStore.atPath(storeRoot);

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
        HealthController healthController =
            new HealthController(new HealthService(jdbc, workspaceStore));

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

            List<String> corsOrigins = corsOrigins();
            config.registerPlugin(new CorsPlugin(cors -> cors.addRule(rule ->
                rule.allowHost(corsOrigins.get(0),
                    corsOrigins.subList(1, corsOrigins.size()).toArray(String[]::new)))));

            // The plugin answers unmatched OPTIONS with 200; preflights should be 204.
            config.routes.options("*", ctx -> ctx.status(HttpStatus.NO_CONTENT));

            sessionController.register(config.routes);
            workspaceController.register(config.routes);
            healthController.register(config.routes);
            RequestCorrelation.register(config.routes);
            ApiErrors.register(config.routes);
        });
    }

    public void start(int port) {
        start(DEFAULT_HOST, port);
    }

    public void start(String host, int port) {
        app.start(host, port);
        log.info("JIT Observatory API listening on http://{}:{} (bound to {})", host, port, host);
    }

    public int port() {
        return app.port();
    }

    public void stop() {
        app.stop();
    }

    public static void main(String[] args) throws SQLException, IOException {
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();

        int port = resolvePort(args);
        String host = resolveHost(args);
        ApiServer server = new ApiServer();
        server.start(host, port);

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "api-shutdown"));
    }

    private static List<String> corsOrigins() {
        String configured = System.getProperty(CORS_ORIGINS_PROPERTY);
        if (configured == null || configured.isBlank()) {
            configured = System.getenv(CORS_ORIGINS_ENV);
        }
        if (configured == null || configured.isBlank()) {
            return DEFAULT_CORS_ORIGINS;
        }

        List<String> origins = Arrays.stream(configured.split(","))
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .toList();
        return origins.isEmpty() ? DEFAULT_CORS_ORIGINS : origins;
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

    private static String resolveHost(String[] args) {
        if (args.length < 2 || args[1] == null || args[1].isBlank()) return DEFAULT_HOST;

        String host = args[1].trim();
        try {
            InetAddress address = InetAddress.getByName(host);
            log.debug("Binding host resolved to {}", address.getHostAddress());
        } catch (UnknownHostException e) {
            log.error("Not a valid host: {}", args[1]);
            System.exit(2);
        }
        return host;
    }
}