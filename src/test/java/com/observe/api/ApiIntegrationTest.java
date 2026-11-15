package com.observe.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.observe.ApiServer;
import com.observe.domain.analysis.model.AnalysisReport;
import com.observe.domain.session.SessionService;
import com.observe.domain.session.serialization.JavaReportSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.io.OutputStream;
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

    /**
     * A complete, realistic log shaped like real JVM output (multi-line
     * <vm_version> children — the single-line shape mis-nests in JITWatch 1.7.0),
     * with deliberately sensitive producer-side content in <args> and
     * <properties> that must never reach the API response.
     */
    private static final String FULL_LOG = """
        <?xml version='1.0' encoding='UTF-8'?>
        <hotspot_log version='160 1' process='1' time_ms='1791305269617'>
        <vm_version>
        <name>
        OpenJDK 64-Bit Server VM
        </name>
        <release>
        27.0.1.0.3+1-2
        </release>
        <info>
        OpenJDK 64-Bit Server VM (27.0.1.0.3+1-2) for windows-amd64 JRE (27.0.1.0.3+1-2), built on 2026-10-24T00:09:05Z
        </info>
        </vm_version>
        <vm_arguments>
        <args>
        -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -Ddb.password=hunter2 -javaagent:C:/Users/somebody/agent.jar
        </args>
        <command>
        com.observe.demo.Test
        </command>
        <launcher>
        SUN_STANDARD
        </launcher>
        <properties>
        sun.boot.library.path=C:/Users/somebody/jdk/bin
        java.class.path=target/classes;target/classes;.;libs/dep.jar
        db.token=letmein
        </properties>
        </vm_arguments>
        <tty>
        [Loaded com.example.Foo from file:/C:/app/classes/]
        </tty>
        <hotspot_log_done method_count='0' stamps='0.10'/>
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

    private static HttpResponse<String> postMultipart(String path, String filename, byte[] content, String name)
        throws Exception {
        return postMultipart(path, filename, content, name, Map.of());
    }

    /**
     * @param fields additional multipart form fields (one part per value, so a
     *               key may repeat, e.g. classLocations); values are sent verbatim
     */
    private static HttpResponse<String> postMultipart(String path, String filename, byte[] content, String name,
                                                      Map<String, List<String>> fields)
        throws Exception {
        String boundary = "jit-observ-test-boundary";
        List<byte[]> parts = new ArrayList<>();
        if (name != null) {
            String namePart = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"name\"\r\n\r\n"
                + name + "\r\n";
            parts.add(namePart.getBytes(StandardCharsets.UTF_8));
        }
        for (Map.Entry<String, List<String>> field : fields.entrySet()) {
            for (String value : field.getValue()) {
                String part = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"" + field.getKey() + "\"\r\n\r\n"
                    + value + "\r\n";
                parts.add(part.getBytes(StandardCharsets.UTF_8));
            }
        }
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

    private static String createSessionAndUpload(String workspaceId, byte[] log, String filename, String name) throws Exception {
        HttpResponse<String> response =
            postMultipart("/workspaces/" + workspaceId + "/sessions", filename, log, name);
        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode session = jsonBody(response);
        assertThat(session.get("workspaceId").asText()).isEqualTo(workspaceId.toLowerCase(Locale.ROOT));
        assertThat(session.get("state").asText()).isEqualTo("DONE");
        assertThat(session.get("done").asBoolean()).isTrue();
        return session.get("id").asText();
    }

    private static JsonNode listSessions(String workspaceId) throws Exception {
        HttpResponse<String> response = get("/workspaces/" + workspaceId + "/sessions");
        assertThat(response.statusCode()).isEqualTo(200);

        JsonNode body = jsonBody(response);
        assertThat(body.has("sessions")).isTrue();
        assertThat(body.has("workspaceName")).isTrue();

        return body.get("sessions");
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

        createSessionAndUpload(id, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test.log", "test");

        HttpResponse<String> put = putJson("/workspaces/" + id);
        assertThat(put.statusCode()).isEqualTo(200);
        JsonNode updateBody = jsonBody(put);
        assertThat(updateBody.get("name").asText()).isEqualTo("renamed");
        assertThat(updateBody.has("sessions")).isFalse();
        assertThat(updateBody.get("sessionCount").asInt()).isEqualTo(1);

        HttpResponse<String> deleted = delete("/workspaces/" + id);
        assertThat(deleted.statusCode()).isEqualTo(204);

        assertError(putJson("/workspaces/not-a-uuid"), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("workspace and session UUID path ids are case-insensitive")
    void test_uuid_path_ids_are_case_insensitive() throws Exception {
        String workspaceId = createWorkspace("case-insensitive-" + UUID.randomUUID());
        String upperWorkspaceId = workspaceId.toUpperCase(Locale.ROOT);

        assertThat(putJson("/workspaces/" + upperWorkspaceId).statusCode()).isEqualTo(200);

        String sessionId = createSessionAndUpload(upperWorkspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log", "test");
        String upperSessionId = sessionId.toUpperCase(Locale.ROOT);

        assertThat(listSessions(upperWorkspaceId).size()).isEqualTo(1);
        assertThat(get("/workspaces/" + upperWorkspaceId + "/sessions/" + upperSessionId + "/parser-info").statusCode())
            .isEqualTo(200);
        assertThat(delete("/workspaces/" + upperWorkspaceId + "/sessions/" + upperSessionId).statusCode())
            .isEqualTo(204);
        assertThat(delete("/workspaces/" + upperWorkspaceId).statusCode()).isEqualTo(204);
    }

    @Test
    @DisplayName("malformed path ids answer INVALID_REQUEST")
    void test_malformed_path_ids_are_rejected() throws Exception {
        assertError(get("/workspaces/not-a-uuid/sessions"), 400, "INVALID_REQUEST");
        assertError(get("/workspaces/not-a-uuid/sessions/not-a-uuid/parser-info"), 400, "INVALID_REQUEST");
        assertError(delete("/workspaces/not-a-uuid/sessions/not-a-uuid"), 400, "INVALID_REQUEST");
        assertError(delete("/workspaces/not-a-uuid"), 400, "INVALID_REQUEST");
        assertError(postMultipart(
            "/workspaces/not-a-uuid/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test"
        ), 400, "INVALID_REQUEST");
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
        String workspaceName = "lifecycle-" + UUID.randomUUID();
        String workspaceId = createWorkspace(workspaceName);
        String sessionId = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "lifecycle.log", "test");

        JsonNode listed = listSessions(workspaceId);
        assertThat(listed.size()).isEqualTo(1);
        assertThat(listed.get(0).get("id").asText()).isEqualTo(sessionId);
        assertThat(listed.get(0).get("state").asText()).isEqualTo("DONE");
        assertThat(jsonBody(get("/workspaces/" + workspaceId + "/sessions")).get("workspaceName").asText()).isEqualTo(workspaceName);

        HttpResponse<String> deleted = delete("/workspaces/" + workspaceId + "/sessions/" + sessionId);
        assertThat(deleted.statusCode()).isEqualTo(204);

        // The now-empty workspace still reports its name (never null when it exists).
        JsonNode emptied = jsonBody(get("/workspaces/" + workspaceId + "/sessions"));
        assertThat(emptied.get("sessions").isArray()).isTrue();
        assertThat(emptied.get("sessions").size()).isZero();
        assertThat(emptied.get("workspaceName").asText()).isEqualTo(workspaceName);
        assertError(get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info"), 404, "SESSION_NOT_FOUND");
    }

    @Test
    @DisplayName("cross-workspace session access returns 404")
    void test_wrong_workspace_returns_404() throws Exception {
        String workspaceBName = "ws-b-" + UUID.randomUUID();
        String workspaceA = createWorkspace("ws-a-" + UUID.randomUUID());
        String workspaceB = createWorkspace(workspaceBName);
        String sessionId = createSessionAndUpload(workspaceA, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "x.log", "test");

        JsonNode emptyKnown = jsonBody(get("/workspaces/" + workspaceB + "/sessions"));
        assertThat(emptyKnown.get("workspaceName").isNull()).isFalse();
        assertThat(emptyKnown.get("workspaceName").asText()).isEqualTo(workspaceBName);
        assertThat(emptyKnown.get("sessions").size()).isZero();

        JsonNode unknown = jsonBody(get("/workspaces/" + UUID.randomUUID() + "/sessions"));
        assertThat(unknown.get("workspaceName").isNull()).isTrue();
        assertThat(unknown.get("sessions").size()).isZero();

        assertError(delete("/workspaces/" + workspaceB + "/sessions/" + sessionId), 404, "SESSION_NOT_FOUND");
        assertError(get("/workspaces/" + workspaceB + "/sessions/" + sessionId + "/parser-info"), 404, "SESSION_NOT_FOUND");

        JsonNode own = listSessions(workspaceA);
        assertThat(own.size()).isEqualTo(1);
        assertThat(own.get(0).get("id").asText()).isEqualTo(sessionId);
        assertThat(own.get(0).get("state").asText()).isEqualTo("DONE");
    }

    @Test
    @DisplayName("successful log upload returns the finished session")
    void test_successful_upload() throws Exception {
        String workspaceId = createWorkspace("upload-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test");

        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode body = jsonBody(response);
        assertThat(body.get("state").asText()).isEqualTo("DONE");
        assertThat(body.get("done").asBoolean()).isTrue();
        assertThat(body.get("name").asText()).isEqualTo("test");
        assertThat(body.get("reportSize").asLong()).isPositive();
        assertThat(body.has("reportPath")).isFalse();
        String sessionId = body.get("id").asText();

        assertThat(Files.exists(storeRoot.resolve(sessionId).resolve("report.ser"))).isTrue();

        HttpResponse<String> info = get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info");
        assertThat(info.statusCode()).isEqualTo(200);
        JsonNode infoBody = jsonBody(info);
        JsonNode parser = infoBody.get("parserInfo");
        assertThat(parser.get("logFile").asText()).isEqualTo("hotspot.log");
        assertThat(parser.get("logFile").asText()).doesNotContain("\\").doesNotContain("/");
        assertThat(parser.get("jdkMajorVersion").asInt()).isZero();
        assertThat(parser.get("headerLines").asInt()).isPositive();
        assertThat(parser.get("parserName").asText()).isEqualTo("JITWatch");
        assertThat(parser.get("parserVersion").asText()).isEqualTo("1.7.0");
        assertThat(parser.get("logFormat").asText()).isEqualTo("HotSpot LogCompilation");
        assertThat(parser.get("hasParseError").isBoolean()).isTrue();
        assertThat(parser.get("parseCompleted").isBoolean()).isTrue();
        assertThat(parser.get("hiddenClassWarningNeeded").isBoolean()).isTrue();
        for (String listField : new String[]{"loggedClassLocations", "configuredClassLocations", "configuredSourceLocations",
            "configurationWarnings", "modelClasses", "parseErrors", "parserWarnings", "parserMessages"}) {
            assertThat(parser.get(listField).isArray()).as(listField).isTrue();
        }
        assertThat(parser.get("mainClass").isNull()).isTrue();
        assertThat(parser.get("vmVersion").isNull()).isTrue();
        assertThat(parser.has("header")).as("raw header lines are not exposed").isFalse();
        assertThat(parser.size()).isEqualTo(25);
    }

    @Test
    @DisplayName("parser-info carries the general contract fields and no sensitive header content")
    void test_parser_info_contract_and_no_sensitive_header_data() throws Exception {
        String workspaceId = createWorkspace("parser-info-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(workspaceId, FULL_LOG.getBytes(StandardCharsets.UTF_8), "hotspot.log", "test");

        HttpResponse<String> resp = get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info");
        assertThat(resp.statusCode()).isEqualTo(200);
        String body = resp.body();
        JsonNode parser = jsonBody(resp).get("parserInfo");

        // General contract fields, populated from the log header.
        assertThat(parser.get("mainClass").asText()).isEqualTo("com.observe.demo.Test");
        assertThat(parser.get("vmVersion").asText()).isEqualTo("27.0.1.0.3+1-2");
        assertThat(parser.get("jdkMajorVersion").asInt()).isEqualTo(27);
        assertThat(parser.get("baseTimestamp").asLong()).isEqualTo(1791305269617L);
        assertThat(parser.get("parseCompleted").asBoolean()).isTrue();
        assertThat(parser.get("hasParseError").asBoolean()).isFalse();
        assertThat(parser.get("classLoaderLines").asInt()).isEqualTo(1);
        assertThat(parser.get("loggedClassLocations").toString()).contains("/C:/app/classes/");
        assertThat(parser.get("configuredClassLocations").toString()).isEqualTo("[]");

        // Sensitive producer-side data from <args> and <properties> is not in the response.
        assertThat(body).doesNotContain("hunter2");
        assertThat(body).doesNotContain("letmein");
        assertThat(body).doesNotContain("sun.boot.library.path");
        assertThat(body).doesNotContain("java.class.path=target");
        assertThat(body).doesNotContain("-javaagent");
        assertThat(body).doesNotContain("-XX:+LogCompilation");
        assertThat(body).doesNotContain("somebody");
        assertThat(body).doesNotContain("hotspot_log_done");
    }

    @Test
    @DisplayName("a legacy report serves normalized parser metadata matching the contract")
    void test_legacy_report_parser_metadata_is_normalized() throws Exception {
        String workspaceId = createWorkspace("legacy-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "hotspot.log", "legacy");

        // Replace the freshly written report with the pre-refactor fixture
        // (serialized by the model that still had vmCommand/locatedClasses/
        // modelParseErrors/header), then read it back through the API.
        Path reportFile = storeRoot.resolve(sessionId).resolve("report.ser");
        assertThat(reportFile).exists();
        try (InputStream legacy = getClass().getResourceAsStream("/legacy/v1-parser-info-report.ser")) {
            assertThat(legacy).as("legacy fixture on the test classpath").isNotNull();
            Files.write(reportFile, legacy.readAllBytes());
        }

        HttpResponse<String> resp = get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info");
        assertThat(resp.statusCode()).isEqualTo(200);
        JsonNode parser = jsonBody(resp).get("parserInfo");

        // Fields required non-null by the OpenAPI contract are normalized, not null.
        assertThat(parser.get("parserName").asText()).isEqualTo("Unknown");
        assertThat(parser.get("parserVersion").asText()).isEqualTo("Unknown");
        assertThat(parser.get("logFormat").asText()).isEqualTo("Unknown");
        assertThat(parser.get("parserName").isNull()).isFalse();
        assertThat(parser.get("parserVersion").isNull()).isFalse();
        assertThat(parser.get("logFormat").isNull()).isFalse();

        // Preserved legacy values keep their meaning; nullable fields stay nullable.
        assertThat(parser.get("baseTimestamp").asLong()).isEqualTo(1728211200000L);
        assertThat(parser.get("mainClass").isNull()).isTrue();
        assertThat(parser.get("vmVersion").isNull()).isTrue();
        assertThat(parser.has("header")).as("raw header lines are not exposed").isFalse();

        // The legacy classLocations/logMessages field names were renamed; renamed
        // fields do not carry over, so those lists serve empty on a legacy report.
        assertThat(parser.get("loggedClassLocations").toString()).isEqualTo("[]");
        assertThat(parser.get("configuredClassLocations").toString()).isEqualTo("[]");
        assertThat(parser.get("configuredSourceLocations").toString()).isEqualTo("[]");
        assertThat(parser.get("configurationWarnings").toString()).isEqualTo("[]");
        assertThat(parser.get("parserWarnings").toString()).isEqualTo("[]");
        assertThat(parser.get("parserMessages").toString()).isEqualTo("[]");
    }

    @Test
    @DisplayName("request configuration fields reach the parser: an invalid class location fails the parse")
    void test_request_config_class_locations_are_strictly_validated() throws Exception {
        String workspaceId = createWorkspace("config-invalid-" + UUID.randomUUID());
        Path missingClasses = tempDir.resolve("missing-classes-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("classLocations", List.of(missingClasses.toString())));

        assertError(response, 422, "INVALID_LOG");
    }

    @Test
    @DisplayName("request configuration fields are accepted: includeJdkSources=false")
    void test_request_config_fields_are_accepted() throws Exception {
        String workspaceId = createWorkspace("config-fields-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("includeJdkSources", List.of("false"),
                "projectDirectory", List.of(tempDir.toString())));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(jsonBody(response).get("state").asText()).isEqualTo("DONE");
    }

    @Test
    @DisplayName("an omitted includeJdkSources field defaults to true and never fails the upload")
    void test_omitted_include_jdk_sources_defaults_to_true() throws Exception {
        String workspaceId = createWorkspace("config-default-" + UUID.randomUUID());

        // Default is includeJdkSources=true: the JDK-source lookup runs against
        // the server's own JDK home. Whether or not a src.zip exists there, the
        // outcome is DONE with configured source locations or a configuration
        // warning — never a failed session.
        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("projectDirectory", List.of(tempDir.toString())));

        assertThat(response.statusCode()).isEqualTo(201);
        JsonNode body = jsonBody(response);
        assertThat(body.get("state").asText()).isEqualTo("DONE");

        HttpResponse<String> info = get("/workspaces/" + workspaceId + "/sessions/" + body.get("id").asText() + "/parser-info");
        assertThat(info.statusCode()).isEqualTo(200);
        JsonNode parser = jsonBody(info).get("parserInfo");
        // The resolved JDK-source configuration is visible in the report.
        assertThat(parser.get("configuredSourceLocations").isArray()).isTrue();
    }

    @Test
    @DisplayName("a comma-separated classLocations value is split into separate locations")
    void test_comma_separated_class_locations_field_is_split() throws Exception {
        String workspaceId = createWorkspace("config-comma-" + UUID.randomUUID());
        Path missingOne = tempDir.resolve("missing-one-" + UUID.randomUUID());
        Path missingTwo = tempDir.resolve("missing-two-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("classLocations", List.of(missingOne + "," + missingTwo)));

        assertError(response, 422, "INVALID_LOG");
    }

    @Test
    @DisplayName("a non-boolean includeJdkSources field answers INVALID_REQUEST")
    void test_malformed_include_jdk_sources_field_answers_invalid_request() throws Exception {
        String workspaceId = createWorkspace("config-broken-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("includeJdkSources", List.of("maybe")));

        assertError(response, 400, "INVALID_REQUEST");
        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("an unknown logFormat field answers INVALID_REQUEST with the known keys")
    void test_unknown_log_format_field_answers_invalid_request() throws Exception {
        String workspaceId = createWorkspace("format-unknown-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("logFormat", List.of("zing")));

        assertError(response, 400, "INVALID_REQUEST");
        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("a known format without a registered parser fails the parse with INVALID_LOG")
    void test_unregistered_log_format_fails_the_parse() throws Exception {
        String workspaceId = createWorkspace("format-j9-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("logFormat", List.of("j9")));

        assertError(response, 422, "INVALID_LOG");
    }

    @Test
    @DisplayName("an explicit logFormat=hotspot parses like the default")
    void test_explicit_hotspot_log_format_parses() throws Exception {
        String workspaceId = createWorkspace("format-hotspot-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test",
            Map.of("logFormat", List.of("hotspot")));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(jsonBody(response).get("state").asText()).isEqualTo("DONE");
    }

    @Test
    @DisplayName("a readable report with null parser info answers REPORT_READ_FAILED")
    void test_null_parser_info_answers_report_read_failed() throws Exception {
        String workspaceId = createWorkspace("null-parser-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(
            workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "hotspot.log", "test");
        Path report = storeRoot.resolve(sessionId).resolve("report.ser");
        try (OutputStream out = Files.newOutputStream(report)) {
            new JavaReportSerializer().write(AnalysisReport.builder().parserInfo(null).build(), out);
        }

        assertError(get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info"),
            404, "REPORT_READ_FAILED");
    }

    @Test
    @DisplayName("oversized multipart requests are rejected without creating a session")
    void oversizedMultipartDoesNotClaimOrLeak() throws Exception {
        String workspaceId = createWorkspace("oversize-" + UUID.randomUUID());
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
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/workspaces/" + workspaceId + "/sessions"))
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(header),
                HttpRequest.BodyPublishers.ofFile(payload), HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n")))
            .build();
        try (WatchService watcher = FileSystems.getDefault().newWatchService()) {
            uploads.register(watcher, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE);

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            assertError(response, 413, "PAYLOAD_TOO_LARGE");
            assertThat(jsonBody(response).get("message").asText()).isEqualTo("Uploaded file exceeds the allowed size");
            // No session should have been created
            JsonNode sessions = listSessions(workspaceId);
            assertThat(sessions.size()).isEqualTo(0);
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

        HttpResponse<String> response = postEmpty(
            "/workspaces/" + workspaceId + "/sessions");

        assertError(response, 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("each create-and-upload request creates a new session")
    void test_create_and_upload_creates_new_session() throws Exception {
        String workspaceId = createWorkspace("done-" + UUID.randomUUID());
        String sessionId1 = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log", "test");
        String sessionId2 = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "b.log", "test");

        assertThat(sessionId1).isNotEqualTo(sessionId2);
        JsonNode sessions = listSessions(workspaceId);
        assertThat(sessions.size()).isEqualTo(2);
    }

    @Test
    @DisplayName("session name from form field overrides filename")
    void test_session_name_from_form_field() throws Exception {
        String workspaceId = createWorkspace("name-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "hotspot.log", "my-session");

        HttpResponse<String> resp = get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info");
        assertThat(resp.statusCode()).isEqualTo(200);
        JsonNode parseResponse = jsonBody(resp);
        JsonNode parser = parseResponse.get("parserInfo");
        assertThat(parser.get("logFile").asText()).isEqualTo("hotspot.log");

        JsonNode sessions = listSessions(workspaceId);
        assertThat(sessions.size()).isEqualTo(1);
        assertThat(sessions.get(0).get("name").asText()).isEqualTo("my-session");
    }

    @Test
    @DisplayName("session name is required")
    void test_session_name_is_required() throws Exception {
        String workspaceId = createWorkspace("noname-" + UUID.randomUUID());

        assertError(postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), null
        ), 400, "INVALID_REQUEST");
        assertError(postMultipart(
            "/workspaces/" + workspaceId + "/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "   "
        ), 400, "INVALID_REQUEST");

        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("session deletion removes persisted files")
    void test_session_deletion_removes_files() throws Exception {
        String workspaceId = createWorkspace("delfiles-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log", "test");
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
        String sessionId = createSessionAndUpload(workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "a.log", "test");
        String otherSession = createSessionAndUpload(otherId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "b.log", "test");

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
