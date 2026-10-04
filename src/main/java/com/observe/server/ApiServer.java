package com.observe.server;

import com.observe.command.Options;
import com.observe.workspace.Workspace;
import com.observe.workspace.session.ParseExecutor;
import com.observe.workspace.session.SessionStore;
import io.javalin.Javalin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

public final class ApiServer {

    private static final Logger log = LoggerFactory.getLogger(ApiServer.class);

    static final int DEFAULT_PORT = 8080;

    /**
     * All interfaces, so the server is reachable from outside its own container.
     */
    static final String HOST = "0.0.0.0";

    /**
     * Ceiling on one request body.
     *
     * <p>This is deliberately a ceiling on a single upload, not a licence to accept
     * one. Every byte accepted here is read from the network and written to disk before
     * anything validates it, and the parse that follows wants around a gigabyte of heap
     * for a log of this size, so an unbounded or very large limit turns a public
     * endpoint into an out-of-memory button. Logs from a busy JVM do get large, hence
     * 256 MB rather than something small - but a log bigger than this belongs on disk
     * somewhere the server reads it from, not in an HTTP body.
     */
    static final long MAX_REQUEST_BYTES = 256L * 1024 * 1024;

    /**
     * Parses allowed to run at once. Each one wants a gigabyte, so this stays small.
     */
    static final int PARSE_THREADS = 1;

    /**
     * Uploads that may wait for a parse thread before new ones are shed.
     */
    static final int PARSE_QUEUE = 16;

    /**
     * Sessions retained. The store evicts the oldest completed one past this.
     */
    static final int SESSION_CAPACITY = 32;

    private final Javalin app;
    private final ParseExecutor executor;

    public ApiServer(Workspace workspace) {
        this(workspace, new Options());
    }

    public ApiServer(Workspace workspace, Options options) {
        SessionStore store = new SessionStore(SESSION_CAPACITY, evicted -> {
            try {
                workspace.deleteSession(evicted.getId());
            } catch (RuntimeException e) {
                log.warn("Could not delete workspace files for {}", evicted.getId(), e);
            }
        });
        this.executor = new ParseExecutor(store, options, PARSE_THREADS, PARSE_QUEUE);

        this.app = Javalin.create(config -> {
            config.http.maxRequestSize = MAX_REQUEST_BYTES;

            new SessionRoutes(store, workspace, executor).register(config.routes);
        });
    }

    public void start(int port) {
        app.start(HOST, port);
        log.info("JIT Observatory API listening on http://{}:{}", HOST, port);
        log.info("Parses: {} concurrent, {} queued, {} sessions retained", PARSE_THREADS, PARSE_QUEUE, SESSION_CAPACITY);
    }

    public void stop() {
        app.stop();
        executor.shutdown();
    }

    public static void main(String[] args) throws IOException {
        int port = port(args);

        Workspace workspace = Workspace.initTempFolder();
        ApiServer server = new ApiServer(workspace);
        server.start(port);

        log.info("Workspace: {}", workspace.root());

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "api-shutdown"));
    }

    /**
     * Port from the first argument, or the default. Anything invalid is a usage error.
     */
    private static int port(String[] args) {
        if (args.length == 0) {
            return DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(args[0]);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException(args[0]);
            }
            return port;
        } catch (NumberFormatException e) {
            log.error("Not a valid port: {}", args[0]);
            System.exit(2);
            return DEFAULT_PORT;
        }
    }
}