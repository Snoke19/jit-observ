package com.observe;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.observe.server.ApplicationContext;
import com.observe.server.CorsOrigins;
import com.observe.server.ServerArgs;
import com.observe.session.SessionService;
import com.observe.shared.web.ApiErrors;
import com.observe.shared.web.RequestCorrelation;
import io.javalin.Javalin;
import io.javalin.config.JavalinConfig;
import io.javalin.config.SizeUnit;
import io.javalin.http.HttpStatus;
import io.javalin.json.JavalinJackson;
import io.javalin.plugin.bundled.CorsPlugin;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jetty.server.handler.GracefulHandler;
import org.slf4j.bridge.SLF4JBridgeHandler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

@Slf4j
public final class ApiServer {

    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final long MAX_REQUEST_BYTES = 256L * 1024 * 1024;

    private final Javalin app;
    private final ApplicationContext context;

    public ApiServer() throws SQLException, IOException {
        this(Path.of("data", "jit-observ.db"), Path.of("data", "workspaces"));
    }

    public ApiServer(Path databasePath, Path storeRoot) throws SQLException, IOException {
        Files.createDirectories(SessionService.temporaryUploadDirectory());
        this.context = new ApplicationContext(databasePath, storeRoot);
        this.app = buildApp(context);
    }

    public void start(int port) {
        start(DEFAULT_HOST, port);
    }

    public void start(String host, int port) {
        app.start(host, port);
        log.info("JIT Observatory API listening on https://{}:{}", host, port);
    }

    public int port() {
        return app.port();
    }

    public void stop() {
        try {
            app.stop();
        } finally {
            context.close();
        }
    }

    public static void main(String[] args) throws SQLException, IOException {
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();

        ServerArgs serverArgs = ServerArgs.parse(args);
        ApiServer server = new ApiServer();
        server.start(serverArgs.host(), serverArgs.port());

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "api-shutdown"));
    }

    private static Javalin buildApp(ApplicationContext ctx) {
        List<String> origins = CorsOrigins.resolve();

        return Javalin.create(config -> {
            config.jsonMapper(jsonMapper());
            configureHttp(config);
            configureCors(config, origins);
            registerRoutes(config, ctx);
        });
    }

    private static void registerRoutes(JavalinConfig config, ApplicationContext ctx) {
        config.routes.options("*", c -> c.status(HttpStatus.NO_CONTENT));
        ctx.registerRoutes(config.routes);
        RequestCorrelation.register(config.routes);
        ApiErrors.register(config.routes);
    }

    private static void configureHttp(JavalinConfig config) {
        // Applies to Context.body() reads, not Jetty multipart parsing.
        config.http.maxRequestSize = MAX_REQUEST_BYTES;
        config.jetty.multipartConfig.cacheDirectory(SessionService.temporaryUploadDirectory().toString());
        config.jetty.multipartConfig.maxFileSize(100, SizeUnit.MB);
        config.jetty.multipartConfig.maxInMemoryFileSize(10, SizeUnit.MB);
        config.jetty.multipartConfig.maxTotalRequestSize(100, SizeUnit.MB);
        // Let in-flight requests (uploads) finish before stop() closes the store and releases the locks.
        config.jetty.modifyServer(server -> {
            server.setStopTimeout(30_000);
            server.setHandler(new GracefulHandler(server.getHandler()));
        });
    }

    private static void configureCors(JavalinConfig config, List<String> origins) {
        config.registerPlugin(new CorsPlugin(cors ->
            cors.addRule(rule -> rule.allowHost(
                origins.get(0),
                origins.subList(1, origins.size()).toArray(String[]::new)
            ))
        ));
    }

    private static JavalinJackson jsonMapper() {
        return new JavalinJackson(
            new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS),
            false
        );
    }
}