package com.observe.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.observe.ApiServer;
import com.observe.session.SessionService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HTTP API integration")
class ApiIntegrationTest {

    private static final String MINIMAL_LOG = """
        <?xml version='1.0' encoding='UTF-8'?>
        <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
        <vm_version>
        <name>OpenJDK 64-Bit Server VM</name>
        </vm_version>
        </hotspot_log>
        """;

    private static ApiServer server;
    private static HttpClient http;
    private static ObjectMapper json;
    private static String base;
    private static Path storeRoot;

    @TempDir
    static Path tempDir;

    @BeforeAll
    static void startServer() throws Exception {
        storeRoot = tempDir.resolve("workspaces");
        server = new ApiServer(tempDir.resolve("test.db"), storeRoot);
        server.start(0);
        base = "http://localhost:" + server.port() + "/api";
        http = HttpClient.newHttpClient();
        json = new ObjectMapper();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> getWithOrigin(String path, String origin) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path))
            .header("Origin", origin)
            .GET()
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> options(String origin) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/workspaces"))
            .header("Origin", origin)
            .header("Access-Control-Request-Method", "POST")
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path)).DELETE().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postEmpty(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path))
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> putJson(String path) throws Exception {
        return putJson(path, "renamed");
    }

    private static HttpResponse<String> putJson(String path, String name) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path))
            .header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString("{\"name\": \"" + name + "\"}"))
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postJson(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/workspaces"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postMultipart(String path, String filename, byte[] content)
        throws Exception {
        String boundary = "jit-observ-test-boundary";
        List<byte[]> parts = new ArrayList<>();
        String head = "--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"" + "log" + "\"; filename=\"" + filename + "\"\r\n"
            + "Content-Type: application/octet-stream\r\n\r\n";
        parts.add(head.getBytes(StandardCharsets.UTF_8));
        parts.add(content);
        parts.add(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        int total = parts.stream().mapToInt(part -> part.length).sum();
        byte[] body = new byte[total];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, body, offset, part.length);
            offset += part.length;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + path))
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body))
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode jsonBody(HttpResponse<String> response) throws Exception {
        return json.readTree(response.body());
    }

    private static void assertError(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        JsonNode body = jsonBody(response);
        assertThat(body.get("code").asText()).isEqualTo(code);
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.size()).isEqualTo(2);
    }

    private static String createWorkspace(String name) throws Exception {
        HttpResponse<String> response = postJson(
            "{\"name\": \"" + name + "\", \"description\": \"integration\"}");
        assertThat(response.statusCode()).isEqualTo(201);
        return jsonBody(response).get("id").asText();
    }

    private static String createSession(String workspaceId) throws Exception {
        HttpResponse<String> response = postEmpty("/workspaces/" + workspaceId + "/sessions");
        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode session = jsonBody(response);
        assertThat(session.get("workspaceId").asText()).isEqualTo(workspaceId);
        assertThat(session.get("state").asText()).isEqualTo("PENDING");
        assertThat(session.get("done").asBoolean()).isFalse();
        return session.get("id").asText();
    }

    private static JsonNode listSessions(String workspaceId) throws Exception {
        HttpResponse<String> response = get("/workspaces/" + workspaceId + "/sessions");
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode sessions = jsonBody(response);
        assertThat(sessions.isArray()).isTrue();
        return sessions;
    }

    private static void uploadLog(String workspaceId, String sessionId, byte[] log, String filename)
        throws Exception {
        HttpResponse<String> response =
            postMultipart("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/upload",
                filename, log);
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = jsonBody(response);
        assertThat(body.get("state").asText()).isEqualTo("DONE");
        assertThat(body.get("done").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("health probe reports UP with component states")
    void test_health() throws Exception {
        HttpResponse<String> response = get("/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
            value -> assertThat(value).startsWith("application/json"));
        JsonNode body = jsonBody(response);
        assertThat(body.get("status").asText()).isEqualTo("UP");
        assertThat(body.get("database").asText()).isEqualTo("UP");
        assertThat(body.get("storage").asText()).isEqualTo("UP");
    }

    @Test
    @DisplayName("CORS allows the local frontend origin, including error responses")
    void test_cors() throws Exception {
        String origin = "http://localhost:5173";

        HttpResponse<String> preflight = options(origin);
        assertThat(preflight.statusCode()).isEqualTo(204);
        assertThat(preflight.headers().firstValue("Access-Control-Allow-Origin")).hasValue(origin);

        HttpResponse<String> listed = getWithOrigin("/workspaces", origin);
        assertThat(listed.statusCode()).isEqualTo(200);
        assertThat(listed.headers().firstValue("Access-Control-Allow-Origin")).hasValue(origin);

        HttpResponse<String> missing = getWithOrigin("/workspaces/does-not-exist", origin);
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(missing.headers().firstValue("Access-Control-Allow-Origin")).hasValue(origin);
    }

    @Test
    @DisplayName("workspace CRUD over HTTP")
    void test_workspace_crud() throws Exception {
        HttpResponse<String> create = postJson("{\"name\":\"crud-ws-" + UUID.randomUUID() + "\"}");
        assertThat(create.statusCode()).isEqualTo(201);
        JsonNode createBody = jsonBody(create);
        String id = createBody.get("id").asText();
        assertThat(createBody.has("sessions")).isFalse();
        assertThat(createBody.get("sessionCount").asInt()).isZero();

        HttpResponse<String> listed = get("/workspaces");
        assertThat(listed.statusCode()).isEqualTo(200);
        assertThat(jsonBody(listed).isArray()).isTrue();

        JsonNode found = null;
        for (JsonNode workspace : jsonBody(listed)) {
            if (workspace.get("id").asText().equals(id)) found = workspace;
        }
        assertThat(found).isNotNull();
        assertThat(found.get("sessionCount").asInt()).isZero();

        createSession(id);

        HttpResponse<String> put = putJson("/workspaces/" + id);
        assertThat(put.statusCode()).isEqualTo(200);
        JsonNode updateBody = jsonBody(put);
        assertThat(updateBody.get("name").asText()).isEqualTo("renamed");
        assertThat(updateBody.has("sessions")).isFalse();
        assertThat(updateBody.get("sessionCount").asInt()).isEqualTo(1);

        HttpResponse<String> deleted = delete("/workspaces/" + id);
        assertThat(deleted.statusCode()).isEqualTo(204);

        assertError(putJson("/workspaces/not-a-uuid"), 404, "WORKSPACE_NOT_FOUND");
    }

    @Test
    @DisplayName("workspace and session UUID path ids are case-insensitive")
    void test_uuid_path_ids_are_case_insensitive() throws Exception {
        String workspaceId = createWorkspace("case-insensitive-" + UUID.randomUUID());
        String upperWorkspaceId = workspaceId.toUpperCase(Locale.ROOT);

        assertThat(putJson("/workspaces/" + upperWorkspaceId).statusCode()).isEqualTo(200);

        HttpResponse<String> createdSession = postEmpty("/workspaces/" + upperWorkspaceId + "/sessions");
        assertThat(createdSession.statusCode()).isEqualTo(201);
        String sessionId = jsonBody(createdSession).get("id").asText();
        String upperSessionId = sessionId.toUpperCase(Locale.ROOT);

        assertThat(listSessions(upperWorkspaceId).size()).isEqualTo(1);
        uploadLog(upperWorkspaceId, upperSessionId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log");
        assertThat(get("/workspaces/" + upperWorkspaceId + "/sessions/" + upperSessionId + "/parser-info").statusCode())
            .isEqualTo(200);
        assertThat(delete("/workspaces/" + upperWorkspaceId + "/sessions/" + upperSessionId).statusCode())
            .isEqualTo(204);
        assertThat(delete("/workspaces/" + upperWorkspaceId).statusCode()).isEqualTo(204);
    }

    @Test
    @DisplayName("workspace validation failures carry INVALID_REQUEST")
    void test_workspace_validation() throws Exception {
        assertError(postJson("{\"name\": \"   \"}"), 400, "INVALID_REQUEST");
        assertError(postJson("{\"name\": \"" + "n".repeat(129) + "\"}"), 400, "INVALID_REQUEST");
        assertError(postJson("{\"name\": \"ok\", \"description\": \"" + "d".repeat(1025) + "\"}"), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("duplicate workspace name returns WORKSPACE_NAME_CONFLICT")
    void test_workspace_name_conflict() throws Exception {
        String name = "conflict-" + UUID.randomUUID();
        createWorkspace(name);

        assertError(postJson("{\"name\": \"" + name + "\", \"description\": \"duplicate\"}"), 409, "WORKSPACE_NAME_CONFLICT");

        String otherId = createWorkspace("other-" + UUID.randomUUID());
        assertError(putJson("/workspaces/" + otherId, name), 409, "WORKSPACE_NAME_CONFLICT");
    }

    @Test
    @DisplayName("malformed JSON carries INVALID_REQUEST")
    void test_malformed_json() throws Exception {
        assertError(postJson("{not json"), 400, "INVALID_REQUEST");
        assertError(postJson("null"), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("session lifecycle over HTTP")
    void test_session_lifecycle() throws Exception {
        String workspaceId = createWorkspace("lifecycle-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);

        JsonNode listed = listSessions(workspaceId);
        assertThat(listed.size()).isEqualTo(1);
        assertThat(listed.get(0).get("id").asText()).isEqualTo(sessionId);
        assertThat(listed.get(0).get("state").asText()).isEqualTo("PENDING");

        HttpResponse<String> deleted = delete("/workspaces/" + workspaceId + "/sessions/" + sessionId);
        assertThat(deleted.statusCode()).isEqualTo(204);

        assertThat(listSessions(workspaceId)).isEmpty();
        assertError(get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info"), 404, "SESSION_NOT_FOUND");
    }

    @Test
    @DisplayName("cross-workspace session access returns 404")
    void test_wrong_workspace_returns_404() throws Exception {
        String workspaceA = createWorkspace("ws-a-" + UUID.randomUUID());
        String workspaceB = createWorkspace("ws-b-" + UUID.randomUUID());
        String sessionId = createSession(workspaceA);

        assertThat(listSessions(workspaceB)).isEmpty();
        assertError(delete("/workspaces/" + workspaceB + "/sessions/" + sessionId), 404, "SESSION_NOT_FOUND");
        assertError(get("/workspaces/" + workspaceB + "/sessions/" + sessionId + "/parser-info"), 404, "SESSION_NOT_FOUND");

        HttpResponse<String> crossUpload = postMultipart(
            "/workspaces/" + workspaceB + "/sessions/" + sessionId + "/upload",
            "x.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8));
        assertThat(crossUpload.statusCode()).isEqualTo(404);
        assertThat(jsonBody(crossUpload).get("code").asText()).isEqualTo("SESSION_NOT_FOUND");

        JsonNode own = listSessions(workspaceA);
        assertThat(own.size()).isEqualTo(1);
        assertThat(own.get(0).get("id").asText()).isEqualTo(sessionId);
        assertThat(own.get(0).get("state").asText()).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("successful log upload returns the finished session")
    void test_successful_upload() throws Exception {
        String workspaceId = createWorkspace("upload-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/upload",
            "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8));

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = jsonBody(response);
        assertThat(body.get("state").asText()).isEqualTo("DONE");
        assertThat(body.get("done").asBoolean()).isTrue();
        assertThat(body.get("name").asText()).isEqualTo("hotspot.log");
        assertThat(body.get("reportSize").asLong()).isPositive();
        assertThat(body.has("reportPath")).isFalse();

        assertThat(Files.exists(storeRoot.resolve(sessionId).resolve("report.ser"))).isTrue();

        HttpResponse<String> info = get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info");
        assertThat(info.statusCode()).isEqualTo(200);
        JsonNode parser = jsonBody(info);
        assertThat(parser.get("logFile").asText()).isEqualTo("hotspot.log");
        assertThat(parser.get("logFile").asText()).doesNotContain("\\").doesNotContain("/");
        assertThat(parser.get("jdkMajorVersion").asInt()).isZero();
        assertThat(parser.get("headerLines").asInt()).isPositive();
        assertThat(parser.get("header").isArray()).isTrue();
        assertThat(parser.size()).isEqualTo(17);
    }

    @Test
    @DisplayName("report storage failure returns 500 and the session can be retried")
    void test_upload_report_storage_failure() throws Exception {
        String workspaceId = createWorkspace("upload-storage-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);
        // A regular file at the session directory prevents the report directory from being created.
        Files.createFile(storeRoot.resolve(sessionId));

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/upload",
            "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8));
        assertError(response, 500, "STORAGE_ERROR");
        assertThat(jsonBody(response).get("message").asText()).isEqualTo("Storage operation failed");
        JsonNode sessions = listSessions(workspaceId);
        assertThat(sessions.size()).isEqualTo(1);
        assertThat(sessions.get(0).get("state").asText()).isEqualTo("FAILED");
        assertThat(sessions.get(0).get("status").asText()).isEqualTo("ERROR");
        assertThat(storeRoot.resolve(sessionId)).doesNotExist();

        uploadLog(workspaceId, sessionId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "hotspot.log");
    }

    @Test
    @DisplayName("oversized multipart requests are rejected before claiming the session")
    void oversizedMultipartDoesNotClaimOrLeak() throws Exception {
        String workspaceId = createWorkspace("oversize-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);
        Path uploads = SessionService.temporaryUploadDirectory();
        Set<Path> before;
        try (var paths = Files.list(uploads)) {
            before = paths.collect(Collectors.toSet());
        }

        // A disk-backed publisher avoids allocating a 100 MiB byte array in the test JVM.
        Path payload = tempDir.resolve("oversized.bin");
        try (var file = new java.io.RandomAccessFile(payload.toFile(), "rw")) {
            file.setLength(100L * 1024 * 1024 + 1);
        }
        String boundary = "oversize-" + UUID.randomUUID();
        String header = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"log\"; filename=\"large.log\"\r\nContent-Type: application/octet-stream\r\n\r\n";
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/upload"))
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(header),
                HttpRequest.BodyPublishers.ofFile(payload), HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n")))
            .build();
        try (WatchService watcher = FileSystems.getDefault().newWatchService()) {
            uploads.register(watcher, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE);

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertError(response, 413, "PAYLOAD_TOO_LARGE");
            assertThat(jsonBody(response).get("message").asText()).isEqualTo("Uploaded file exceeds the allowed size");
            JsonNode sessions = listSessions(workspaceId);
            assertThat(sessions.size()).isEqualTo(1);
            assertThat(sessions.get(0).get("id").asText()).isEqualTo(sessionId);
            assertThat(sessions.get(0).get("state").asText()).isEqualTo("PENDING");
            awaitDirectoryContents(uploads, before, watcher);
        }
    }

    private static void awaitDirectoryContents(Path directory, Set<Path> expected, WatchService watcher) throws Exception {
        Set<Path> actual = filesIn(directory);
        long remainingNanos = TimeUnit.SECONDS.toNanos(5);
        long deadline = System.nanoTime() + remainingNanos;
        while (!actual.equals(expected) && remainingNanos > 0) {
            WatchKey key = watcher.poll(remainingNanos, TimeUnit.NANOSECONDS);
            if (key == null) break;
            key.pollEvents();
            key.reset();
            actual = filesIn(directory);
            remainingNanos = deadline - System.nanoTime();
        }
        assertThat(actual).isEqualTo(expected);
    }

    private static Set<Path> filesIn(Path directory) throws Exception {
        try (var paths = Files.list(directory)) {
            return paths.collect(Collectors.toSet());
        }
    }

    @Test
    @DisplayName("missing log part returns 400")
    void test_missing_log_part() throws Exception {
        String workspaceId = createWorkspace("nopart-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);

        HttpResponse<String> response = postEmpty(
            "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/upload");

        assertError(response, 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("re-upload to a DONE session returns 409 with a stable code")
    void test_upload_to_done_session_returns_409() throws Exception {
        String workspaceId = createWorkspace("done-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);
        uploadLog(workspaceId, sessionId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log");

        HttpResponse<String> retry = postMultipart(
            "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/upload",
            "b.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8));

        assertError(retry, 409, "SESSION_NOT_PENDING");
    }

    @Test
    @DisplayName("session deletion removes persisted files")
    void test_session_deletion_removes_files() throws Exception {
        String workspaceId = createWorkspace("delfiles-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);
        uploadLog(workspaceId, sessionId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log");
        assertThat(Files.exists(storeRoot.resolve(sessionId).resolve("report.ser"))).isTrue();

        assertThat(delete("/workspaces/" + workspaceId + "/sessions/" + sessionId).statusCode())
            .isEqualTo(204);

        assertThat(Files.exists(storeRoot.resolve(sessionId))).isFalse();
        assertError(get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info"), 404,
            "SESSION_NOT_FOUND");
    }

    @Test
    @DisplayName("workspace deletion removes persisted session files")
    void test_workspace_deletion_removes_files() throws Exception {
        String workspaceId = createWorkspace("wsdel-" + UUID.randomUUID());
        String otherId = createWorkspace("wsdel-other-" + UUID.randomUUID());
        String sessionId = createSession(workspaceId);
        String otherSession = createSession(otherId);
        uploadLog(workspaceId, sessionId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log");
        uploadLog(otherId, otherSession, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "b.log");

        assertThat(delete("/workspaces/" + workspaceId).statusCode()).isEqualTo(204);

        assertThat(Files.exists(storeRoot.resolve(sessionId))).isFalse();
        assertThat(Files.exists(storeRoot.resolve(otherSession).resolve("report.ser"))).isTrue();
        assertThat(listSessions(workspaceId)).isEmpty();
        JsonNode remaining = listSessions(otherId);
        assertThat(remaining.size()).isEqualTo(1);
        assertThat(remaining.get(0).get("id").asText()).isEqualTo(otherSession);
        assertThat(remaining.get(0).get("state").asText()).isEqualTo("DONE");
    }
}
