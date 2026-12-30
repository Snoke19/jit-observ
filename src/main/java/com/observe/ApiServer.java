package com.observe;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.observe.domain.session.SessionUploadProcessor;
import com.observe.server.ApplicationContext;
import com.observe.server.CorsOrigins;
import com.observe.server.ServerArgs;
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
        Files.createDirectories(SessionUploadProcessor.temporaryUploadDirectory());
        this.context = new ApplicationContext(databasePath, storeRoot);
        this.app = buildApp(context);
    }

    public void start(int port) {
        start(DEFAULT_HOST, port);
    }

    public void start(String host, int port) {
        app.start(host, port);
        log.info("JIT Observatory API listening on http://{}:{}", host, port);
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

        warnIfJavapUnavailable();

        ServerArgs serverArgs = ServerArgs.parse(args);
        ApiServer server = new ApiServer();
        server.start(serverArgs.host(), serverArgs.port());

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "api-shutdown"));
    }

    private static void warnIfJavapUnavailable() {
        if (inProcessJavapAvailable()) {
            return;
        }
        boolean hasJdkJdeps = ModuleLayer.boot().findModule("jdk.jdeps").isPresent();
        boolean hasExternalJavap = externalJavapAvailable();
        if (hasJdkJdeps && hasExternalJavap) {
            log.warn("JITWatch bytecode lookup will spawn an external javap process per class, which makes parsing slow. "
                + "Start the JVM with --add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED to enable in-process javap.");
        } else if (hasExternalJavap) {
            log.warn("JITWatch bytecode lookup will spawn an external javap process per class, which makes parsing slow. "
                + "Run on a full JDK with --add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED to enable in-process javap.");
        } else {
            log.warn("Neither the jdk.jdeps module nor a javap executable is available in this runtime; "
                + "bytecode lookup will fail for all classes. Run on a full JDK "
                + "(recommended with --add-exports jdk.jdeps/com.sun.tools.javap=ALL-UNNAMED for in-process javap).");
        }
    }

    private static boolean inProcessJavapAvailable() {
        return ModuleLayer.boot().findModule("jdk.jdeps")
            .map(module -> module.isExported("com.sun.tools.javap", ApiServer.class.getModule()))
            .orElse(false);
    }

    private static boolean externalJavapAvailable() {
        String javaHome = System.getProperty("java.home");
        if (javaHome == null || javaHome.isBlank()) {
            return false;
        }
        Path binDir = Path.of(javaHome, "bin");
        return Files.isExecutable(binDir.resolve("javap"))
            || Files.isExecutable(binDir.resolve("javap.exe"));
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
        config.http.maxRequestSize = MAX_REQUEST_BYTES;
        config.jetty.multipartConfig.cacheDirectory(SessionUploadProcessor.temporaryUploadDirectory().toString());
        config.jetty.multipartConfig.maxFileSize(100, SizeUnit.MB);
        config.jetty.multipartConfig.maxInMemoryFileSize(10, SizeUnit.MB);
        config.jetty.multipartConfig.maxTotalRequestSize(100, SizeUnit.MB);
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