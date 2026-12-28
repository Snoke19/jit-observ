package com.observe.shared.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.observe.exception.*;
import com.observe.shared.persistence.PersistenceAccessException;
import com.observe.shared.persistence.PersistenceConstraintViolationException;
import com.observe.shared.transaction.TransactionException;
import io.javalin.Javalin;
import jakarta.servlet.ServletException;
import org.eclipse.jetty.http.HttpException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.concurrent.CompletionException;

import static com.observe.shared.persistence.PersistenceConstraintViolationException.Type.UNIQUE;
import static org.assertj.core.api.Assertions.assertThat;

class ApiErrorsIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static Javalin app;
    private static String base;

    @BeforeAll
    static void startServer() {
        app = Javalin.create(config -> {
            ApiErrors.register(config.routes);
            config.routes.get("/errors/{kind}", ctx -> throwMappedException(ctx.pathParam("kind")));
        });
        app.start(0);
        base = "http://localhost:" + app.port();
    }

    @AfterAll
    static void stopServer() {
        if (app != null) {
            app.stop();
        }
    }

    private static void throwMappedException(String kind) throws Exception {
        switch (kind) {
            case "workspace" -> throw new WorkspaceMissingException("workspace-id");
            case "workspace-conflict" -> throw new WorkspaceConflictException("workspace conflict");
            case "session" -> throw new SessionNotFoundException("session-id");
            case "method" -> throw new MethodNotFoundException("method-id");
            case "invalid-log" ->
                throw new InvalidLogFileException("session-id", "ParserFactory parser detail at C:\\private\\logs\\upload.log");
            case "storage" -> throw new StorageFailedException("session-id");
            case "persistence-access" ->
                throw new PersistenceAccessException("query failed", new SQLException("database unavailable"));
            case "persistence-constraint" ->
                throw new PersistenceConstraintViolationException("conflict", UNIQUE, new SQLException("unique"));
            case "transaction" -> throw new TransactionException("transaction failed");
            case "invalid-request" -> throw new IllegalArgumentException("bad request");
            case "upload" -> throw new UploadFileException("Missing 'log' file part");
            case "report-missing" -> throw new ReportFileNotFoundException("session-id");
            case "report-read" -> throw new SerializeReadException("Report could not be read", new IOException());
            case "multipart" -> throw new ServletException(
                new HttpException.RuntimeException(400, "bad multipart",
                    new CompletionException(
                        new IllegalArgumentException("invalid boundary")))
            );
            case "multipart-size" -> throw new ServletException(
                new HttpException.RuntimeException(400, "bad multipart",
                    new CompletionException(
                        new IllegalStateException("max length exceeded: 104857600")))
            );
            case "generic" -> throw new Exception("internal error");
            case "no-such-element" -> throw new NoSuchElementException("unrelated lookup");
            default -> throw new IllegalArgumentException("unknown test exception");
        }
    }

    private static void assertError(String kind, int status, ApiErrorCode code) throws Exception {
        HttpResponse<String> response = get(kind);

        assertThat(response.statusCode()).isEqualTo(status);
        JsonNode body = JSON.readTree(response.body());
        assertThat(body.get("code").asText()).isEqualTo(code.name());
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.size()).isEqualTo(2);
    }

    private static JsonNode response() throws Exception {
        return JSON.readTree(get("invalid-log").body());
    }

    private static HttpResponse<String> get(String kind) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/errors/" + kind)).GET().build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void invalidLogResponseDoesNotExposeParserDetails() throws Exception {
        JsonNode body = response();

        assertThat(body.get("code").asText()).isEqualTo(ApiErrorCode.INVALID_LOG.name());
        assertThat(body.get("message").asText()).isEqualTo("Invalid log file");
        assertThat(body.toString()).doesNotContain("ParserFactory", "parser detail", "C:\\private\\logs");
    }

    @Test
    void specializedHandlersProduceTheirExpectedHttpErrors() throws Exception {
        assertError("workspace", 404, ApiErrorCode.WORKSPACE_NOT_FOUND);
        assertError("workspace-conflict", 409, ApiErrorCode.WORKSPACE_NAME_CONFLICT);
        assertError("session", 404, ApiErrorCode.SESSION_NOT_FOUND);
        assertError("method", 404, ApiErrorCode.METHOD_NOT_FOUND);
        assertError("invalid-log", 422, ApiErrorCode.INVALID_LOG);
        assertError("storage", 500, ApiErrorCode.STORAGE_ERROR);
        assertError("persistence-access", 500, ApiErrorCode.STORAGE_ERROR);
        assertError("persistence-constraint", 500, ApiErrorCode.STORAGE_ERROR);
        assertError("transaction", 500, ApiErrorCode.STORAGE_ERROR);
        assertError("invalid-request", 400, ApiErrorCode.INVALID_REQUEST);
        assertError("upload", 400, ApiErrorCode.INVALID_REQUEST);
        assertError("report-missing", 404, ApiErrorCode.REPORT_READ_FAILED);
        assertError("report-read", 422, ApiErrorCode.REPORT_READ_FAILED);
        assertError("multipart", 400, ApiErrorCode.INVALID_REQUEST);
        assertError("multipart-size", 413, ApiErrorCode.PAYLOAD_TOO_LARGE);
        assertError("generic", 500, ApiErrorCode.INTERNAL_ERROR);
        assertError("no-such-element", 500, ApiErrorCode.INTERNAL_ERROR);
    }
}
