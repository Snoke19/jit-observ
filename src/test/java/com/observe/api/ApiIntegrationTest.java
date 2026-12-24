package com.observe.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.observe.ApiServer;
import com.observe.domain.analysis.AnalysisReport;
import com.observe.domain.compiled_methods.model.CompiledMethodsInfo;
import com.observe.domain.session.SessionService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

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
     * A realistic log containing sensitive producer-side values in <args>
     * and <properties>. Those values must never appear in API responses.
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
    private static Path projectDirectory;
    private static Path jdkHome;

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

        projectDirectory = Files.createDirectory(tempDir.resolve("project"));
        Files.createDirectories(projectDirectory.resolve("target/classes"));

        jdkHome = Files.createDirectory(tempDir.resolve("jdk"));
        Path lib = Files.createDirectories(jdkHome.resolve("lib"));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(lib.resolve("src.zip")))) {
            zip.putNextEntry(new ZipEntry("java/lang/Object.java"));
            zip.write("package java.lang;\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    private static HttpResponse<String> send(HttpRequest request) throws Exception {
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(base + path));
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return send(request(path).GET().build());
    }

    private static HttpResponse<String> getWithOrigin(String path, String origin) throws Exception {
        return send(request(path).header("Origin", origin).GET().build());
    }

    private static HttpResponse<String> options(String origin) throws Exception {
        return send(request("/workspaces")
            .header("Origin", origin)
            .header("Access-Control-Request-Method", "POST")
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .build());
    }

    private static HttpResponse<String> delete(String path) throws Exception {
        return send(request(path).DELETE().build());
    }

    private static HttpResponse<String> postEmpty(String path) throws Exception {
        return send(request(path).POST(HttpRequest.BodyPublishers.noBody()).build());
    }

    private static HttpResponse<String> putJson(String path) throws Exception {
        return putJson(path, "renamed");
    }

    private static HttpResponse<String> putJson(String path, String name) throws Exception {
        return send(request(path)
            .header("Content-Type", "application/json")
            .PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("name", name))))
            .build());
    }

    private static HttpResponse<String> postJson(String body) throws Exception {
        return send(request("/workspaces")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build());
    }

    private static Map<String, List<String>> defaultConfiguration() {
        return Map.of(
            "logFormat", List.of("hotspot"),
            "projectDirectory", List.of(projectDirectory.toString()),
            "jdkHome", List.of(jdkHome.toString())
        );
    }

    private static Map<String, List<String>> configuration(String field, List<String> values) {
        Map<String, List<String>> configuration = new HashMap<>(defaultConfiguration());
        configuration.put(field, values);
        return configuration;
    }

    private static HttpResponse<String> postMultipart(String path, String filename, byte[] content, String name) throws Exception {
        return postMultipart(path, filename, content, name, defaultConfiguration());
    }

    private static HttpResponse<String> postMultipart(String path,
                                                      String filename,
                                                      byte[] content,
                                                      String name,
                                                      Map<String, List<String>> fields) throws Exception {
        String boundary = "jit-observ-test-boundary";
        ByteArrayOutputStream body = new ByteArrayOutputStream();

        if (name != null) {
            writePart(body, boundary, "name", name);
        }

        for (Map.Entry<String, List<String>> field : fields.entrySet()) {
            for (String value : field.getValue()) {
                writePart(body, boundary, field.getKey(), value);
            }
        }

        body.write(("--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"log\"; filename=\"" + filename + "\"\r\n"
            + "Content-Type: application/octet-stream\r\n\r\n"
        ).getBytes(StandardCharsets.UTF_8));

        body.write(content);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        return send(request(path)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
            .build());
    }

    private static void writePart(ByteArrayOutputStream body, String boundary, String name, String value) throws Exception {
        body.write(("--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
            + value + "\r\n"
        ).getBytes(StandardCharsets.UTF_8));
    }

    private static JsonNode jsonBody(HttpResponse<String> response) throws Exception {
        return json.readTree(response.body());
    }

    private static JsonNode findWorkspace(JsonNode listing, String id) {
        for (JsonNode workspace : listing) {
            if (workspace.get("id").asText().equals(id)) {
                return workspace;
            }
        }
        return null;
    }

    private static void assertError(HttpResponse<String> response, int status, String code) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);

        JsonNode body = jsonBody(response);
        assertThat(body.get("code").asText()).isEqualTo(code);
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.size()).isEqualTo(2);
    }

    private static String createWorkspace(String name) throws Exception {
        String body = json.writeValueAsString(Map.of("name", name, "description", "integration"));

        HttpResponse<String> response = postJson(body);
        assertThat(response.statusCode()).isEqualTo(201);

        return jsonBody(response).get("id").asText();
    }

    private static String createSessionAndUpload(String workspaceId, byte[] log, String filename, String name) throws Exception {
        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            filename,
            log,
            name
        );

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

    private static Path reportPath(String sessionId) {
        return storeRoot.resolve(sessionId).resolve("report.json");
    }

    private static String parserInfoPath(String workspaceId, String sessionId) {
        return "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/parser-info";
    }

    private static String compilationTimelinePath(String workspaceId, String sessionId) {
        return "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/compilation-timeline";
    }

    private static String deoptimizationTimelinePath(String workspaceId, String sessionId) {
        return "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/deoptimization-timeline";
    }

    private static void awaitDirectoryContents(Path directory, Set<Path> expected, WatchService watcher) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        Set<Path> actual = filesIn(directory);

        while (!actual.equals(expected)) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                break;
            }

            var key = watcher.poll(remaining, TimeUnit.NANOSECONDS);
            if (key == null) {
                break;
            }

            key.pollEvents();
            key.reset();
            actual = filesIn(directory);
        }

        assertThat(actual).isEqualTo(expected);
    }

    @Test
    @DisplayName("CORS allows the local frontend origin, including error responses")
    void cors_allows_local_frontend_origin() throws Exception {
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
    void workspace_crud() throws Exception {
        String name = "crud-ws-" + UUID.randomUUID();

        HttpResponse<String> create = postJson(json.writeValueAsString(Map.of("name", name)));
        assertThat(create.statusCode()).isEqualTo(201);

        JsonNode created = jsonBody(create);
        String id = created.get("id").asText();

        assertThat(created.has("sessions")).isFalse();
        assertThat(created.get("sessionCount").asInt()).isZero();

        HttpResponse<String> listed = get("/workspaces");
        assertThat(listed.statusCode()).isEqualTo(200);
        assertThat(jsonBody(listed).isArray()).isTrue();

        JsonNode found = findWorkspace(jsonBody(listed), id);
        assertThat(found).isNotNull();
        assertThat(found.get("sessionCount").asInt()).isZero();

        createSessionAndUpload(
            id,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test.log",
            "test"
        );

        JsonNode relisted = findWorkspace(jsonBody(get("/workspaces")), id);
        assertThat(relisted).isNotNull();
        assertThat(relisted.get("sessionCount").asInt()).isEqualTo(1);

        HttpResponse<String> update = putJson("/workspaces/" + id);
        assertThat(update.statusCode()).isEqualTo(200);

        JsonNode updated = jsonBody(update);
        assertThat(updated.get("name").asText()).isEqualTo("renamed");
        assertThat(updated.has("sessions")).isFalse();
        assertThat(updated.get("sessionCount").asInt()).isEqualTo(1);

        assertThat(delete("/workspaces/" + id).statusCode()).isEqualTo(204);
        assertError(putJson("/workspaces/not-a-uuid"), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("workspace and session UUID path ids are case-insensitive")
    void uuid_path_ids_are_case_insensitive() throws Exception {
        String workspaceId = createWorkspace("case-insensitive-" + UUID.randomUUID());
        String upperWorkspaceId = workspaceId.toUpperCase(Locale.ROOT);

        assertThat(putJson("/workspaces/" + upperWorkspaceId).statusCode()).isEqualTo(200);

        String sessionId = createSessionAndUpload(
            upperWorkspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "a.log",
            "test"
        );
        String upperSessionId = sessionId.toUpperCase(Locale.ROOT);

        assertThat(listSessions(upperWorkspaceId)).hasSize(1);
        assertThat(get(parserInfoPath(upperWorkspaceId, upperSessionId)).statusCode()).isEqualTo(200);
        assertThat(delete("/workspaces/" + upperWorkspaceId + "/sessions/" + upperSessionId).statusCode()).isEqualTo(204);
        assertThat(delete("/workspaces/" + upperWorkspaceId).statusCode()).isEqualTo(204);
    }

    @Test
    @DisplayName("malformed path ids answer INVALID_REQUEST")
    void malformed_path_ids_are_rejected() throws Exception {
        assertError(get("/workspaces/not-a-uuid/sessions"), 400, "INVALID_REQUEST");
        assertError(get("/workspaces/not-a-uuid/sessions/not-a-uuid/parser-info"), 400, "INVALID_REQUEST");
        assertError(get("/workspaces/not-a-uuid/sessions/not-a-uuid/compilation-timeline"), 400, "INVALID_REQUEST");
        assertError(delete("/workspaces/not-a-uuid/sessions/not-a-uuid"), 400, "INVALID_REQUEST");
        assertError(delete("/workspaces/not-a-uuid"), 400, "INVALID_REQUEST");
        assertError(
            postMultipart("/workspaces/not-a-uuid/sessions", "hotspot.log", MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "test"),
            400,
            "INVALID_REQUEST"
        );
    }

    @Test
    @DisplayName("workspace validation failures carry INVALID_REQUEST")
    void workspace_validation_is_enforced() throws Exception {
        assertError(postJson("{\"name\": \"   \"}"), 400, "INVALID_REQUEST");
        assertError(
            postJson("{\"name\": \"" + "n".repeat(129) + "\"}"),
            400,
            "INVALID_REQUEST"
        );
        assertError(
            postJson("{\"name\": \"ok\", \"description\": \"" + "d".repeat(1025) + "\"}"),
            400,
            "INVALID_REQUEST"
        );
    }

    @Test
    @DisplayName("duplicate workspace name returns WORKSPACE_NAME_CONFLICT")
    void duplicate_workspace_name_returns_conflict() throws Exception {
        String name = "conflict-" + UUID.randomUUID();
        createWorkspace(name);

        assertError(
            postJson(json.writeValueAsString(Map.of("name", name, "description", "duplicate"))),
            409,
            "WORKSPACE_NAME_CONFLICT"
        );

        String otherId = createWorkspace("other-" + UUID.randomUUID());
        assertError(putJson("/workspaces/" + otherId, name), 409, "WORKSPACE_NAME_CONFLICT");
    }

    @Test
    @DisplayName("malformed JSON carries INVALID_REQUEST")
    void malformed_json_is_rejected() throws Exception {
        assertError(postJson("{not json"), 400, "INVALID_REQUEST");
        assertError(postJson("null"), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("session lifecycle over HTTP")
    void session_lifecycle() throws Exception {
        String workspaceName = "lifecycle-" + UUID.randomUUID();
        String workspaceId = createWorkspace(workspaceName);

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "lifecycle.log",
            "test"
        );

        JsonNode sessions = listSessions(workspaceId);
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).get("id").asText()).isEqualTo(sessionId);
        assertThat(sessions.get(0).get("state").asText()).isEqualTo("DONE");

        JsonNode listing = jsonBody(get("/workspaces/" + workspaceId + "/sessions"));
        assertThat(listing.get("workspaceName").asText()).isEqualTo(workspaceName);

        assertThat(delete("/workspaces/" + workspaceId + "/sessions/" + sessionId).statusCode()).isEqualTo(204);

        JsonNode emptied = jsonBody(get("/workspaces/" + workspaceId + "/sessions"));
        assertThat(emptied.get("sessions").isArray()).isTrue();
        assertThat(emptied.get("sessions")).isEmpty();
        assertThat(emptied.get("workspaceName").asText()).isEqualTo(workspaceName);

        assertError(get(parserInfoPath(workspaceId, sessionId)), 404, "SESSION_NOT_FOUND");
    }

    @Test
    @DisplayName("cross-workspace session access returns 404")
    void cross_workspace_session_access_is_rejected() throws Exception {
        String workspaceBName = "ws-b-" + UUID.randomUUID();
        String workspaceA = createWorkspace("ws-a-" + UUID.randomUUID());
        String workspaceB = createWorkspace(workspaceBName);

        String sessionId = createSessionAndUpload(
            workspaceA,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "x.log",
            "test"
        );

        JsonNode emptyKnown = jsonBody(get("/workspaces/" + workspaceB + "/sessions"));
        assertThat(emptyKnown.get("workspaceName").asText()).isEqualTo(workspaceBName);
        assertThat(emptyKnown.get("sessions")).isEmpty();

        JsonNode unknown = jsonBody(get("/workspaces/" + UUID.randomUUID() + "/sessions"));
        assertThat(unknown.get("workspaceName").isNull()).isTrue();
        assertThat(unknown.get("sessions")).isEmpty();

        assertError(delete("/workspaces/" + workspaceB + "/sessions/" + sessionId), 404, "SESSION_NOT_FOUND");
        assertError(get(parserInfoPath(workspaceB, sessionId)), 404, "SESSION_NOT_FOUND");

        JsonNode own = listSessions(workspaceA);
        assertThat(own).hasSize(1);
        assertThat(own.get(0).get("id").asText()).isEqualTo(sessionId);
        assertThat(own.get(0).get("state").asText()).isEqualTo("DONE");
    }

    @Test
    @DisplayName("successful log upload returns the finished session and persists a JSON report")
    void successful_upload_persists_json_report() throws Exception {
        String workspaceId = createWorkspace("upload-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test"
        );

        assertThat(response.statusCode()).isEqualTo(201);

        JsonNode body = jsonBody(response);
        assertThat(body.get("state").asText()).isEqualTo("DONE");
        assertThat(body.get("done").asBoolean()).isTrue();
        assertThat(body.get("name").asText()).isEqualTo("test");
        assertThat(body.get("reportSize").asLong()).isPositive();
        assertThat(body.has("reportPath")).isFalse();

        String sessionId = body.get("id").asText();
        assertThat(reportPath(sessionId)).exists();

        HttpResponse<String> info = get(parserInfoPath(workspaceId, sessionId));
        assertThat(info.statusCode()).isEqualTo(200);

        JsonNode parser = jsonBody(info).get("parserInfo");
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

        for (String field : List.of(
            "loggedClassLocations",
            "configuredClassLocations",
            "configuredSourceLocations",
            "configurationWarnings",
            "modelClasses",
            "parseErrors",
            "parserWarnings",
            "parserMessages"
        )) {
            assertThat(parser.get(field).isArray()).as(field).isTrue();
        }

        assertThat(parser.get("configuredClassLocations").get(0).asText())
            .isEqualTo(projectDirectory.resolve("target/classes").toString());
        assertThat(parser.get("configuredSourceLocations")).hasSize(1);

        assertThat(parser.get("mainClass").isNull()).isTrue();
        assertThat(parser.get("vmVersion").isNull()).isTrue();
        assertThat(parser.has("header")).as("raw header lines are not exposed").isFalse();
        assertThat(parser.size()).isEqualTo(25);
    }

    @Test
    @DisplayName("parser-info exposes general metadata without sensitive header content")
    void parser_info_exposes_safe_metadata_only() throws Exception {
        String workspaceId = createWorkspace("parser-info-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            FULL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "test"
        );

        HttpResponse<String> response = get(parserInfoPath(workspaceId, sessionId));
        assertThat(response.statusCode()).isEqualTo(200);

        String body = response.body();
        JsonNode parser = jsonBody(response).get("parserInfo");

        assertThat(parser.get("mainClass").asText()).isEqualTo("com.observe.demo.Test");
        assertThat(parser.get("vmVersion").asText()).isEqualTo("27.0.1.0.3+1-2");
        assertThat(parser.get("jdkMajorVersion").asInt()).isEqualTo(27);
        assertThat(parser.get("baseTimestamp").asLong()).isEqualTo(1791305269617L);
        assertThat(parser.get("parseCompleted").asBoolean()).isTrue();
        assertThat(parser.get("hasParseError").asBoolean()).isFalse();
        assertThat(parser.get("classLoaderLines").asInt()).isEqualTo(1);
        assertThat(parser.get("loggedClassLocations").toString()).contains("/C:/app/classes/");
        assertThat(parser.get("configuredClassLocations").get(0).asText())
            .isEqualTo(projectDirectory.resolve("target/classes").toString());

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
    @DisplayName("an older JSON report serves normalized parser metadata")
    void older_json_report_parser_metadata_is_normalized() throws Exception {
        String workspaceId = createWorkspace("legacy-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "legacy"
        );

        String oldReport = """
            {
              "parserInfo": {
                "baseTimestamp": 1728211200000,
                "classLocations": [],
                "logMessages": []
              },
              "compiledMethodsInfo": null
            }
            """;

        Files.writeString(reportPath(sessionId), oldReport, StandardCharsets.UTF_8);

        HttpResponse<String> response = get(parserInfoPath(workspaceId, sessionId));
        assertThat(response.statusCode()).isEqualTo(200);

        JsonNode parser = jsonBody(response).get("parserInfo");

        assertThat(parser.get("parserName").asText()).isEqualTo("null");
        assertThat(parser.get("parserVersion").asText()).isEqualTo("null");
        assertThat(parser.get("logFormat").asText()).isEqualTo("null");

        assertThat(parser.get("baseTimestamp").asLong()).isEqualTo(1728211200000L);
        assertThat(parser.get("mainClass").isNull()).isTrue();
        assertThat(parser.get("vmVersion").isNull()).isTrue();
        assertThat(parser.has("header")).isFalse();

        assertThat(parser.get("loggedClassLocations").isArray()).isTrue();
        assertThat(parser.get("loggedClassLocations")).isEmpty();
        assertThat(parser.get("parserMessages").isArray()).isTrue();
        assertThat(parser.get("parserMessages")).isEmpty();
    }

    @Test
    @DisplayName("a readable JSON report with null parser info answers REPORT_READ_FAILED")
    void null_parser_info_answers_report_read_failed() throws Exception {
        String workspaceId = createWorkspace("null-parser-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "test"
        );

        json.writeValue(
            reportPath(sessionId).toFile(),
            AnalysisReport.builder().parserInfo(null).build()
        );

        assertError(
            get(parserInfoPath(workspaceId, sessionId)),
            404,
            "REPORT_READ_FAILED"
        );
    }

    private static String methodsLog(String... methods) {
        StringBuilder log = new StringBuilder("""
            <?xml version='1.0' encoding='UTF-8'?>
            <hotspot_log version='160 1' process='4711' time_ms='1794175368794'>
            <vm_version>
            <name>
            OpenJDK 64-Bit Server VM
            </name>
            <release>
            17.0.21+11-LTS
            </release>
            <info>
            OpenJDK 64-Bit Server VM (17.0.21+11-LTS) for windows-amd64 JRE (17.0.21+11-LTS)
            </info>
            </vm_version>
            <vm_arguments>
            <args>
            -XX:+UnlockDiagnosticVMOptions -XX:+LogCompilation -Xshare:off
            </args>
            <command>
            com.observe.demo.Test
            </command>
            <launcher>
            SUN_STANDARD
            </launcher>
            </vm_arguments>
            <start_compile_thread name='C2 CompilerThread0' thread='2' process='1' stamp='0.001'/>
            """);
        for (int i = 0; i < methods.length; i++) {
            String compileId = String.valueOf(i + 1);
            String method = methods[i];
            String queuedStamp = String.format(Locale.ROOT, "%.3f", 0.100 + i);
            String taskStamp = String.format(Locale.ROOT, "%.3f", 0.105 + i);
            String doneStamp = String.format(Locale.ROOT, "%.3f", 0.110 + i);
            String nmethodStamp = String.format(Locale.ROOT, "%.3f", 0.112 + i);
            log.append("<task_queued compile_id='").append(compileId).append("' method='").append(method)
                .append("' bytes='60' count='100' iicount='100' level='4' stamp='").append(queuedStamp).append("'/>\n");
            log.append("<task compile_id='").append(compileId).append("' method='").append(method)
                .append("' bytes='60' count='100' level='4' stamp='").append(taskStamp).append("'>\n")
                .append("<phase name='test_phase' custom='keep'/>\n")
                .append("<task_done success='1' nmsize='256' count='100' stamp='").append(doneStamp).append("'/>\n")
                .append("</task>\n");
            log.append("<nmethod compile_id='").append(compileId).append("' compiler='c2' level='4' size='512' method='")
                .append(method).append("' bytes='60' count='100' iicount='100' stamp='").append(nmethodStamp).append("'/>\n");
        }
        log.append("</hotspot_log>");
        return log.toString();
    }

    @Test
    @DisplayName("a legacy report without a compiled-methods section yields empty methods and zero statistics")
    void report_without_methods_section_answers_empty_methods() throws Exception {
        String workspaceId = createWorkspace("legacy-methods-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "test"
        );

        json.writeValue(
            reportPath(sessionId).toFile(),
            AnalysisReport.builder().compiledMethodsInfo(null).build()
        );

        String methodsPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods";
        JsonNode methods = jsonBody(get(methodsPath));
        assertThat(methods.get("data").get("methods")).isEmpty();
        assertThat(methods.get("pagination").get("total").asInt()).isZero();
        JsonNode options = jsonBody(get(methodsPath + "/options"));
        assertThat(options.get("data")).isEmpty();
        assertThat(options.get("pagination").get("total").asInt()).isZero();
        assertThat(jsonBody(get(methodsPath + "/statistics")).get("compilationCount").asInt()).isZero();
        assertThat(jsonBody(get(methodsPath.replace("/methods", "/methods-packages")))).isEmpty();
    }

    @Test
    @DisplayName("methods/options is an empty page when the report lists no methods")
    void methods_options_are_empty_without_methods() throws Exception {
        String workspaceId = createWorkspace("method-options-empty-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "options-empty"
        );

        json.writeValue(
            reportPath(sessionId).toFile(),
            AnalysisReport.builder().compiledMethodsInfo(new CompiledMethodsInfo()).build()
        );

        JsonNode options = jsonBody(get("/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods/options"));

        assertThat(options.get("data")).isEmpty();
        assertThat(options.get("pagination").get("total").asInt()).isZero();
    }

    @Test
    @DisplayName("methods/options returns only the identity fields of every compiled method")
    void methods_options_return_lightweight_method_identity() throws Exception {
        String workspaceId = createWorkspace("method-options-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            methodsLog(
                "java.lang.Integer toString (I)Ljava/lang/String;",
                "java.util.ArrayList size ()I"
            ).getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "options"
        );

        String methodsPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods";
        JsonNode options = jsonBody(get(methodsPath + "/options"));

        assertThat(options.get("data")).hasSize(2);
        assertThat(options.get("pagination").get("total").asInt()).isEqualTo(2);

        JsonNode first = options.get("data").get(0);
        assertThat(first.get("methodName").asText()).isEqualTo("toString");
        assertThat(first.get("signature").asText()).isEqualTo("java.lang.Integer");
        assertThat(first.get("returnTypeName").asText()).isEqualTo("java.lang.String");
        assertThat(first.get("paramTypeNames")).hasSize(1);
        assertThat(first.get("paramTypeNames").get(0).asText()).isEqualTo("int");

        Set<String> fields = new HashSet<>();
        first.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder(
            "methodId", "methodName", "signature", "returnTypeName", "paramTypeNames");

        // The option id is the stable identifier of the method-detail endpoint.
        assertThat(get(methodsPath + "/" + first.get("methodId").asText()).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("methods/options paginates and searches the stored methods")
    void methods_options_paginate_and_search() throws Exception {
        String workspaceId = createWorkspace("method-options-page-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            methodsLog(
                "java.lang.Integer toString (I)Ljava/lang/String;",
                "java.util.ArrayList size ()I",
                "java.util.concurrent.TimeUnit toMillis (J)J"
            ).getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "options-page"
        );

        String optionsPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods/options";

        JsonNode defaults = jsonBody(get(optionsPath));
        Set<String> fields = new HashSet<>();
        defaults.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("data", "pagination");
        assertThat(defaults.get("data")).hasSize(3);
        assertThat(defaults.get("pagination").get("limit").asInt()).isEqualTo(50);
        assertThat(defaults.get("pagination").get("offset").asInt()).isZero();
        assertThat(defaults.get("pagination").get("total").asInt()).isEqualTo(3);
        assertThat(defaults.get("pagination").get("totalPages").asInt()).isEqualTo(1);
        assertThat(defaults.get("pagination").get("hasNext").asBoolean()).isFalse();
        assertThat(defaults.get("pagination").get("hasPrevious").asBoolean()).isFalse();

        JsonNode middle = jsonBody(get(optionsPath + "?limit=1&offset=1"));
        assertThat(middle.get("data")).hasSize(1);
        assertThat(middle.get("data").get(0).get("methodName").asText()).isEqualTo("size");
        assertThat(middle.get("pagination").get("total").asInt()).isEqualTo(3);
        assertThat(middle.get("pagination").get("totalPages").asInt()).isEqualTo(3);
        assertThat(middle.get("pagination").get("hasNext").asBoolean()).isTrue();
        assertThat(middle.get("pagination").get("hasPrevious").asBoolean()).isTrue();

        JsonNode last = jsonBody(get(optionsPath + "?limit=2&offset=2"));
        assertThat(last.get("data")).hasSize(1);
        assertThat(last.get("data").get(0).get("methodName").asText()).isEqualTo("toMillis");
        assertThat(last.get("pagination").get("hasNext").asBoolean()).isFalse();
        assertThat(last.get("pagination").get("hasPrevious").asBoolean()).isTrue();

        JsonNode beyond = jsonBody(get(optionsPath + "?limit=10&offset=10"));
        assertThat(beyond.get("data")).isEmpty();
        assertThat(beyond.get("pagination").get("total").asInt()).isEqualTo(3);

        assertThat(jsonBody(get(optionsPath + "?limit=500")).get("data")).hasSize(3);

        JsonNode byName = jsonBody(get(optionsPath + "?search=toMillis"));
        assertThat(byName.get("data")).hasSize(1);
        assertThat(byName.get("pagination").get("total").asInt()).isEqualTo(1);

        JsonNode byClass = jsonBody(get(optionsPath + "?search=concurrent"));
        assertThat(byClass.get("data")).hasSize(1);
        assertThat(byClass.get("data").get(0).get("methodName").asText()).isEqualTo("toMillis");

        JsonNode caseInsensitive = jsonBody(get(optionsPath + "?search=STRING"));
        assertThat(caseInsensitive.get("data")).hasSize(1);
        assertThat(caseInsensitive.get("data").get(0).get("methodName").asText()).isEqualTo("toString");

        JsonNode blank = jsonBody(get(optionsPath + "?search=%20"));
        assertThat(blank.get("data")).hasSize(3);
        assertThat(blank.get("pagination").get("total").asInt()).isEqualTo(3);

        JsonNode searchAndPage = jsonBody(get(optionsPath + "?search=java&limit=1&offset=1"));
        assertThat(searchAndPage.get("data")).hasSize(1);
        assertThat(searchAndPage.get("data").get(0).get("methodName").asText()).isEqualTo("size");
        assertThat(searchAndPage.get("pagination").get("total").asInt()).isEqualTo(3);
        assertThat(searchAndPage.get("pagination").get("hasNext").asBoolean()).isTrue();

        // `%` is escaped, so it matches nothing instead of every method.
        assertThat(jsonBody(get(optionsPath + "?search=%25")).get("data")).isEmpty();

        assertError(get(optionsPath + "?limit=0"), 400, "INVALID_REQUEST");
        assertError(get(optionsPath + "?limit=501"), 400, "INVALID_REQUEST");
        assertError(get(optionsPath + "?limit=abc"), 400, "INVALID_REQUEST");
        assertError(get(optionsPath + "?offset=-1"), 400, "INVALID_REQUEST");
    }

    private static JsonNode methodByName(JsonNode report, String methodName) {
        for (JsonNode method : report.get("methods")) {
            if (methodName.equals(method.get("methodName").asText())) {
                return method;
            }
        }

        throw new AssertionError("No compiled method named " + methodName);
    }

    private static JsonNode methodDetail(String methodsPath, JsonNode method) throws Exception {
        return jsonBody(get(methodsPath + "/" + method.get("methodId").asText()));
    }

    private static JsonNode timelineEntry(JsonNode detail, String compileId) {
        for (JsonNode entry : detail.get("compilationTimelineEntries")) {
            if (compileId.equals(entry.get("compileId").asText())) {
                return entry;
            }
        }

        throw new AssertionError("No compilation timeline entry with compile id " + compileId);
    }

    @Test
    @DisplayName("methods endpoints scope rows and counters to the filter params")
    void methods_endpoints_filter_rows_and_count_packages() throws Exception {
        String workspaceId = createWorkspace("methods-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            methodsLog(
                "java.lang.Integer toString (I)Ljava/lang/String;",
                "java.util.ArrayList size ()I",
                "java.util.concurrent.TimeUnit toMillis (J)J"
            ).getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "test"
        );

        String methodsPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods";

        JsonNode unfilteredBody = jsonBody(get(methodsPath));
        JsonNode unfiltered = unfilteredBody.get("data");
        Set<String> fields = new HashSet<>();
        unfiltered.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactly("methods");
        assertThat(unfiltered.get("methods")).hasSize(3);
        assertThat(unfilteredBody.get("pagination").get("total").asInt()).isEqualTo(3);
        assertThat(unfilteredBody.get("pagination").get("limit").asInt()).isEqualTo(50);
        assertThat(unfilteredBody.get("pagination").get("offset").asInt()).isZero();

        JsonNode statistics = jsonBody(get(methodsPath + "/statistics"));
        assertThat(statistics.get("compiledMemberCount").asInt()).isEqualTo(3);
        assertThat(statistics.get("compilationCount").asInt()).isEqualTo(3);
        assertThat(statistics.get("emittedCount").asInt()).isEqualTo(3);
        assertThat(statistics.get("failedCount").asInt()).isZero();
        assertThat(statistics.get("staleCount").asInt()).isZero();
        assertThat(statistics.get("nativeBytesKnown").asLong()).isEqualTo(768L);
        assertThat(statistics.get("compilersCount").get("C2").asLong()).isEqualTo(3L);
        assertThat(statistics.get("compilationKindsCount")).isEmpty();
        assertThat(statistics.get("levelsCount").get("LEVEL_4").asLong()).isEqualTo(3L);

        // Statistics always cover the whole session, regardless of methods filters and pagination.
        JsonNode filteredStatistics = jsonBody(get(
            methodsPath + "/statistics?search=zzz&packageFilter=com.other&limit=1&offset=2"));
        assertThat(filteredStatistics).isEqualTo(statistics);

        JsonNode firstMethod = unfiltered.get("methods").get(0);
        HttpResponse<String> detailResponse = get(methodsPath + "/" + firstMethod.get("methodId").asText());
        assertThat(detailResponse.statusCode()).isEqualTo(200);
        JsonNode detail = jsonBody(detailResponse);
        assertThat(detail.size()).isEqualTo(14);
        assertThat(detail.has("uuid")).isFalse();
        assertThat(detail.has("methodId")).isTrue();
        assertThat(detail.get("methodId").asText()).isEqualTo(firstMethod.get("methodId").asText());
        assertThat(UUID.fromString(detail.get("methodId").asText()).toString()).isEqualTo(firstMethod.get("methodId").asText());
        JsonNode timelineEntry = detail.get("compilationTimelineEntries").get(0);
        assertThat(timelineEntry.size()).isEqualTo(7);
        assertThat(timelineEntry.get("taskFailed").asBoolean()).isFalse();
        assertThat(timelineEntry.get("failureReason").isNull()).isTrue();
        assertThat(timelineEntry.get("task").get("additionalTags")).hasSize(2);
        assertThat(timelineEntry.get("task").get("additionalTags").get(0).get("tagName").asText())
            .isEqualTo("phase");
        assertThat(timelineEntry.get("task").get("additionalTags").get(0).get("attributes").get("name").asText())
            .isEqualTo("test_phase");
        assertThat(timelineEntry.get("task").get("additionalTags").get(0).get("attributes").get("custom").asText())
            .isEqualTo("keep");
        assertThat(timelineEntry.get("task").get("additionalTags").get(1).get("tagName").asText())
            .isEqualTo("task_done");
        assertThat(timelineEntry.get("task").get("additionalTags").get(1).get("attributes").get("success").asText())
            .isEqualTo("1");

        HttpResponse<String> missingMethodResponse = get(methodsPath + "/" + UUID.randomUUID());
        assertThat(missingMethodResponse.statusCode()).isEqualTo(404);
        JsonNode missingMethodBody = jsonBody(missingMethodResponse);
        assertThat(missingMethodBody.get("code").asText()).isEqualTo("METHOD_NOT_FOUND");
        assertThat(missingMethodBody.get("message").asText()).isEqualTo("Method not found");
        assertThat(missingMethodBody.size()).isEqualTo(2);

        assertThat(firstMethod.get("signature").asText()).isEqualTo("java.lang.Integer");
        assertThat(firstMethod.get("methodName").asText()).isEqualTo("toString");
        assertThat(firstMethod.get("returnTypeName").asText()).isEqualTo("String");
        assertThat(firstMethod.get("paramTypeNames").toString()).isEqualTo("[\"int\"]");

        JsonNode page = jsonBody(get(methodsPath + "?limit=1&offset=1"));
        assertThat(page.get("data").get("methods")).hasSize(1);
        assertThat(page.get("data").get("methods").get(0).get("methodName").asText()).isEqualTo("size");
        assertThat(page.get("pagination").get("total").asInt()).isEqualTo(3);
        assertThat(page.get("pagination").get("offset").asInt()).isEqualTo(1);

        JsonNode oneToken = jsonBody(get(methodsPath + "?packageFilter=java.util"));
        assertThat(oneToken.get("data").get("methods")).hasSize(2);
        assertThat(oneToken.get("pagination").get("total").asInt()).isEqualTo(2);

        assertThat(jsonBody(get(methodsPath + "?packageFilter=java.util.concurrent"))
            .get("data").get("methods")).hasSize(1);
        assertThat(jsonBody(get(methodsPath + "?packageFilter=java.lang.String"))
            .get("data").get("methods")).isEmpty();

        JsonNode orFiltered = jsonBody(get(methodsPath + "?packageFilter=java.lang,java.util.concurrent"));
        assertThat(orFiltered.get("data").get("methods")).hasSize(2);

        JsonNode unknownToken = jsonBody(get(methodsPath + "?packageFilter=zzz.unknown"));
        assertThat(unknownToken.get("data").get("methods")).isEmpty();
        assertThat(unknownToken.get("pagination").get("total").asInt()).isZero();

        assertThat(jsonBody(get(methodsPath + "?packageFilter=%20")).get("data").get("methods")).hasSize(3);

        JsonNode searched = jsonBody(get(methodsPath + "?search=toString"));
        assertThat(searched.get("data").get("methods")).hasSize(1);
        assertThat(searched.get("data").get("methods").get(0).get("methodName").asText()).isEqualTo("toString");
        assertThat(searched.get("pagination").get("total").asInt()).isEqualTo(1);

        // Search covers the whole session before pagination, not only the requested page.
        JsonNode searchedAfterOffset = jsonBody(get(methodsPath + "?search=toMillis&limit=1&offset=0"));
        assertThat(searchedAfterOffset.get("data").get("methods")).hasSize(1);
        assertThat(searchedAfterOffset.get("data").get("methods").get(0).get("methodName").asText()).isEqualTo("toMillis");
        assertThat(searchedAfterOffset.get("pagination").get("total").asInt()).isEqualTo(1);

        assertThat(jsonBody(get(methodsPath + "?search=STRING")).get("data").get("methods")).hasSize(1);
        assertThat(jsonBody(get(methodsPath + "?search=zzz")).get("data").get("methods")).isEmpty();
        assertThat(jsonBody(get(methodsPath + "?search=%20")).get("data").get("methods")).hasSize(3);

        JsonNode both = jsonBody(get(methodsPath + "?search=toMillis&packageFilter=java.util.concurrent"));
        assertThat(both.get("data").get("methods")).hasSize(1);
        assertThat(both.get("data").get("methods").get(0).get("methodName").asText()).isEqualTo("toMillis");

        HttpResponse<String> packages = get(methodsPath.replace("/methods", "/methods-packages"));
        assertThat(packages.statusCode()).isEqualTo(200);

        assertThat(jsonBody(packages)).isEqualTo(json.readTree(
            "{\"java\":3,\"java.lang\":1,\"java.util\":2,\"java.util.concurrent\":1}"));
    }

    @Test
    @DisplayName("compiled-method endpoints reject sessions outside their owning workspace")
    void methods_endpoints_are_scoped_to_the_owning_workspace() throws Exception {
        String workspaceId = createWorkspace("methods-scope-" + UUID.randomUUID());
        String otherWorkspaceId = createWorkspace("methods-scope-other-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            methodsLog("java.util.ArrayList size ()I").getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "scope"
        );

        String foreignMethodsPath = "/workspaces/" + otherWorkspaceId + "/sessions/" + sessionId + "/methods";
        assertError(get(foreignMethodsPath), 404, "SESSION_NOT_FOUND");
        assertError(get(foreignMethodsPath + "/statistics"), 404, "SESSION_NOT_FOUND");
        assertError(get(foreignMethodsPath + "/options"), 404, "SESSION_NOT_FOUND");
        assertError(get(foreignMethodsPath.replace("/methods", "/methods-packages")), 404, "SESSION_NOT_FOUND");

        String missingMethodsPath = "/workspaces/" + workspaceId + "/sessions/" + UUID.randomUUID() + "/methods";
        assertError(get(missingMethodsPath), 404, "SESSION_NOT_FOUND");
        assertError(get(missingMethodsPath + "/statistics"), 404, "SESSION_NOT_FOUND");
    }

    @Test
    @DisplayName("methods/statistics returns zero counters for a session without methods")
    void methods_statistics_are_zero_for_empty_session() throws Exception {
        String workspaceId = createWorkspace("methods-stats-empty-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "stats-empty"
        );

        JsonNode statistics = jsonBody(get(
            "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods/statistics"));

        assertThat(statistics.get("compiledMemberCount").asInt()).isZero();
        assertThat(statistics.get("compilationCount").asInt()).isZero();
        assertThat(statistics.get("emittedCount").asInt()).isZero();
        assertThat(statistics.get("failedCount").asInt()).isZero();
        assertThat(statistics.get("staleCount").asInt()).isZero();
        assertThat(statistics.get("nativeBytesKnown").asLong()).isZero();
        assertThat(statistics.get("compilersCount")).isEmpty();
        assertThat(statistics.get("compilationKindsCount")).isEmpty();
        assertThat(statistics.get("levelsCount")).isEmpty();
    }

    /**
     * A real HotSpot log with three compilation attempts: one emitted C1
     * compilation, one stale attempt ({@code <failure reason='stale task'/>})
     * and one ordinary failure ({@code <failure reason='not compilable'/>}).
     * The stale attempt also carries {@code success='0'}, so it is counted as
     * both stale and task-failed.
     */
    @Test
    @DisplayName("a stale compilation attempt is counted as stale and as a failed completion")
    void stale_compilation_is_counted_as_stale_and_not_failed() throws Exception {
        String workspaceId = createWorkspace("stale-" + UUID.randomUUID());

        byte[] log = Files.readAllBytes(Path.of(
            Objects.requireNonNull(getClass().getResource("/hotspot-stale-compilation.log")).toURI()));

        String sessionId = createSessionAndUpload(workspaceId, log, "hotspot.log", "stale");

        String methodsPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods";

        JsonNode report = jsonBody(get(methodsPath)).get("data");
        JsonNode statistics = jsonBody(get(methodsPath + "/statistics"));

        assertThat(report.get("methods")).hasSize(2);
        assertThat(statistics.get("compiledMemberCount").asInt()).isEqualTo(1);
        assertThat(statistics.get("compilationCount").asInt()).isEqualTo(3);
        assertThat(statistics.get("emittedCount").asInt()).isEqualTo(1);
        // Two attempts did not produce an nmethod; both reported success='0',
        // so both are task-failed, and the stale one is also counted as stale.
        assertThat(statistics.get("failedCount").asInt()).isEqualTo(2);
        assertThat(statistics.get("staleCount").asInt()).isEqualTo(1);

        JsonNode hashCode = methodDetail(methodsPath, methodByName(report, "hashCode"));

        JsonNode staleEntry = timelineEntry(hashCode, "2");
        assertThat(staleEntry.get("taskFailed").asBoolean()).isTrue();
        assertThat(staleEntry.get("failureReason").asText()).isEqualTo("stale task");

        JsonNode emittedEntry = timelineEntry(hashCode, "1");
        assertThat(emittedEntry.get("taskFailed").asBoolean()).isFalse();

        JsonNode failedEntry = timelineEntry(methodDetail(methodsPath, methodByName(report, "toString")), "3");
        assertThat(failedEntry.get("taskFailed").asBoolean()).isTrue();
        assertThat(failedEntry.get("failureReason").asText()).isEqualTo("not compilable");
    }

    @Test
    @DisplayName("deoptimization-timeline returns runtime events in stable timestamp order")
    void deoptimization_timeline_returns_runtime_events() throws Exception {
        String workspaceId = createWorkspace("deopt-" + UUID.randomUUID());
        byte[] log = Files.readAllBytes(Path.of(
            Objects.requireNonNull(getClass().getResource("/hotspot-runtime-deoptimization.log")).toURI()));

        String sessionId = createSessionAndUpload(workspaceId, log, "hotspot.log", "deopt");

        JsonNode timeline = jsonBody(get(deoptimizationTimelinePath(workspaceId, sessionId)));

        assertThat(timeline.isArray()).isTrue();
        assertThat(timeline).hasSize(5);
        assertThat(timeline).extracting(event -> event.get("type").asText()).containsExactly(
            "UNCOMMON_TRAP",
            "MAKE_NOT_ENTRANT",
            "DEPENDENCY_FAILED",
            "DEPENDENCY_FAILED",
            "MAKE_NOT_ENTRANT"
        );

        JsonNode trap = timeline.get(0);
        assertThat(trap.get("timestampMillis").asDouble()).isEqualTo(75.0);
        assertThat(trap.get("compileId").asText()).isEqualTo("23");
        assertThat(trap.get("compiler").asText()).isEqualTo("C2");
        assertThat(trap.get("compilationKind").asText()).isEqualTo("OSR");
        assertThat(trap.get("method").asText()).isEqualTo("DeoptProbe main ([Ljava/lang/String;)V");
        assertThat(trap.get("bci").asInt()).isEqualTo(15);
        assertThat(trap.get("reason").asText()).isEqualTo("unstable_if");
        assertThat(trap.get("action").asText()).isEqualTo("reinterpret");
        assertThat(trap.get("debugId").asText()).isEqualTo("0");
        assertThat(trap.get("attributes").get("thread").asText()).isEqualTo("25952");

        JsonNode dependency = timeline.get(2);
        assertThat(dependency.get("compileId").isNull()).isTrue();
        assertThat(dependency.get("method").isNull()).isTrue();
        assertThat(dependency.get("attributes").get("type").asText()).isEqualTo("unique_concrete_method_4");
        assertThat(timeline.get(3)).isEqualTo(dependency);
    }

    @Test
    @DisplayName("deoptimization-timeline is empty when the log has no runtime events")
    void deoptimization_timeline_is_empty_without_events() throws Exception {
        String workspaceId = createWorkspace("deopt-empty-" + UUID.randomUUID());
        String sessionId = createSessionAndUpload(
            workspaceId, MINIMAL_LOG.getBytes(StandardCharsets.UTF_8), "hotspot.log", "empty");

        JsonNode timeline = jsonBody(get(deoptimizationTimelinePath(workspaceId, sessionId)));

        assertThat(timeline.isArray()).isTrue();
        assertThat(timeline).isEmpty();
    }

    @Test
    @DisplayName("compilation-timeline returns chronological QUEUE/NMETHOD events")
    void compilation_timeline_returns_chronological_events() throws Exception {
        String workspaceId = createWorkspace("timeline-" + UUID.randomUUID());

        byte[] log = Files.readAllBytes(Path.of(
            Objects.requireNonNull(getClass().getResource("/hotspot-stale-compilation.log")).toURI()));

        String sessionId = createSessionAndUpload(workspaceId, log, "hotspot.log", "timeline");

        JsonNode timeline = jsonBody(get(compilationTimelinePath(workspaceId, sessionId)));

        assertThat(timeline.isArray()).isTrue();
        assertThat(timeline).hasSize(4);

        assertThat(timeline.get(0).get("type").asText()).isEqualTo("QUEUE");
        assertThat(timeline.get(0).get("timestampMillis").asDouble()).isEqualTo(100.0);
        JsonNode method = timeline.get(0).get("method");
        assertThat(method.get("methodName").asText()).isEqualTo("hashCode");
        assertThat(method.get("signature").asText()).isEqualTo("java.lang.String");
        assertThat(method.get("returnTypeName").asText()).isEqualTo("int");
        // The JSON node is Iterable, so isEmpty() passes for null too; the
        // documented shape is an array, and [] distinguishes "no arguments"
        // from null ("parameters unknown").
        assertThat(method.get("paramTypeNames").isArray()).isTrue();
        assertThat(method.get("paramTypeNames")).isEmpty();
        assertThat(timeline.get(0).get("level").asText()).isEqualTo("LEVEL_3");
        // The task_queued tag carries no compiler; it is only known once the
        // compilation runs (see the NMETHOD event below).
        assertThat(timeline.get(0).get("compiler").isNull()).isTrue();

        assertThat(timeline.get(1).get("type").asText()).isEqualTo("NMETHOD");
        assertThat(timeline.get(1).get("timestampMillis").asDouble()).isEqualTo(110.0);
        assertThat(timeline.get(1).get("compiler").asText()).isEqualTo("C1");

        // Failed recompilation of the same method and a failed compilation of
        // a second method stay on the timeline: they are observed queue events.
        assertThat(timeline.get(2).get("type").asText()).isEqualTo("QUEUE");
        assertThat(timeline.get(3).get("type").asText()).isEqualTo("QUEUE");
        assertThat(timeline.get(3).get("compiler").isNull()).isTrue();

        double previous = -1.0;
        for (JsonNode event : timeline) {
            double timestamp = event.get("timestampMillis").asDouble();
            assertThat(timestamp).isGreaterThanOrEqualTo(previous);
            previous = timestamp;
        }

        String methodsPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/methods";
        JsonNode report = jsonBody(get(methodsPath)).get("data");
        String hashCodeId = methodByName(report, "hashCode").get("methodId").asText();
        String toStringId = methodByName(report, "toString").get("methodId").asText();

        assertThat(get(methodsPath + "/" + hashCodeId).statusCode()).isEqualTo(200);
        assertThat(get(methodsPath + "/" + toStringId).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("compilation-timeline is empty when the log has no compilation events")
    void compilation_timeline_is_empty_without_events() throws Exception {
        String workspaceId = createWorkspace("timeline-empty-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "empty"
        );

        JsonNode timeline = jsonBody(get(compilationTimelinePath(workspaceId, sessionId)));

        assertThat(timeline.isArray()).isTrue();
        assertThat(timeline).isEmpty();
    }

    @Test
    @DisplayName("compilation-timeline of an unknown session answers SESSION_NOT_FOUND")
    void compilation_timeline_of_an_unknown_session_is_rejected() throws Exception {
        String workspaceId = createWorkspace("timeline-missing-" + UUID.randomUUID());

        assertError(
            get(compilationTimelinePath(workspaceId, UUID.randomUUID().toString())),
            404,
            "SESSION_NOT_FOUND"
        );
    }

    @Test
    @DisplayName("a legacy report without a timeline section answers an empty timeline")
    void compilation_timeline_of_a_legacy_report_is_empty() throws Exception {
        String workspaceId = createWorkspace("timeline-legacy-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "legacy"
        );

        Files.writeString(reportPath(sessionId), "{\"parserInfo\":{\"logFile\":\"legacy.log\"}}");

        JsonNode timeline = jsonBody(get(compilationTimelinePath(workspaceId, sessionId)));

        assertThat(timeline.isArray()).isTrue();
        assertThat(timeline).isEmpty();
    }

    @Test
    @DisplayName("histograms return exact value frequencies for compilation durations, bytecode sizes and native sizes")
    void histograms_return_exact_value_frequencies() throws Exception {
        String workspaceId = createWorkspace("histograms-" + UUID.randomUUID());

        byte[] log = Files.readAllBytes(Path.of(
            Objects.requireNonNull(getClass().getResource("/hotspot-stale-compilation.log")).toURI()));

        String sessionId = createSessionAndUpload(workspaceId, log, "hotspot.log", "histograms");

        String histogramPath = "/workspaces/" + workspaceId + "/sessions/" + sessionId + "/histogram/";

        // One emitted compilation: task stamp 0.105 -> nmethod stamp 0.110 = 5 ms.
        JsonNode compilationTimes = jsonBody(get(histogramPath + "compilation-times"));
        assertThat(compilationTimes).hasSize(1);
        assertThat(compilationTimes.get(0).get("value").asDouble()).isEqualTo(5.0);
        assertThat(compilationTimes.get(0).get("count").asLong()).isEqualTo(1);

        // hashCode emitted bytes='60' then failed a recompilation without an
        // nmethod; the last emitted nmethod still counts. toString never
        // emitted one and is excluded.
        JsonNode bytecodeSizes = jsonBody(get(histogramPath + "bytecode-size"));
        assertThat(bytecodeSizes).hasSize(1);
        assertThat(bytecodeSizes.get(0).get("value").asDouble()).isEqualTo(60.0);
        assertThat(bytecodeSizes.get(0).get("count").asLong()).isEqualTo(1);

        // Only the emitted compilation has a task_done nmsize='72'.
        JsonNode nativeSizes = jsonBody(get(histogramPath + "nativecode-size"));
        assertThat(nativeSizes).hasSize(1);
        assertThat(nativeSizes.get(0).get("value").asDouble()).isEqualTo(72.0);
        assertThat(nativeSizes.get(0).get("count").asLong()).isEqualTo(1);

        String otherWorkspaceId = createWorkspace("histograms-other-" + UUID.randomUUID());

        for (String kind : List.of("compilation-times", "bytecode-size", "nativecode-size")) {
            assertError(
                get("/workspaces/not-a-uuid/sessions/" + sessionId + "/histogram/" + kind),
                400,
                "INVALID_REQUEST"
            );
            assertError(
                get("/workspaces/" + workspaceId + "/sessions/not-a-uuid/histogram/" + kind),
                400,
                "INVALID_REQUEST"
            );
            assertError(
                get("/workspaces/" + otherWorkspaceId + "/sessions/" + sessionId + "/histogram/" + kind),
                404,
                "SESSION_NOT_FOUND"
            );
        }
    }

    @Test
    @DisplayName("a missing projectDirectory answers INVALID_REQUEST")
    void missing_project_directory_is_rejected() throws Exception {
        String workspaceId = createWorkspace("config-no-project-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            Map.of(
                "logFormat", List.of("hotspot"),
                "jdkHome", List.of(jdkHome.toString())
            )
        );

        assertError(response, 400, "INVALID_REQUEST");
        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("a missing jdkHome answers INVALID_REQUEST")
    void missing_jdk_home_is_rejected() throws Exception {
        String workspaceId = createWorkspace("config-no-jdk-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            Map.of(
                "logFormat", List.of("hotspot"),
                "projectDirectory", List.of(projectDirectory.toString())
            )
        );

        assertError(response, 400, "INVALID_REQUEST");
        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("a project directory that does not exist fails parsing")
    void missing_project_directory_path_fails_parsing() throws Exception {
        String workspaceId = createWorkspace("config-invalid-" + UUID.randomUUID());
        Path missingProject = tempDir.resolve("missing-project-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            configuration("projectDirectory", List.of(missingProject.toString()))
        );

        assertError(response, 422, "INVALID_LOG");
    }

    @Test
    @DisplayName("a project without target/classes parses with a configuration warning")
    void missing_class_locations_warns() throws Exception {
        String workspaceId = createWorkspace("config-warn-" + UUID.randomUUID());
        Path project = Files.createDirectory(tempDir.resolve("empty-project-" + UUID.randomUUID()));

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            configuration("projectDirectory", List.of(project.toString()))
        );

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(jsonBody(response).get("state").asText()).isEqualTo("DONE");

        HttpResponse<String> info = get(parserInfoPath(workspaceId, jsonBody(response).get("id").asText()));
        assertThat(info.statusCode()).isEqualTo(200);

        JsonNode parser = jsonBody(info).get("parserInfo");
        assertThat(parser.get("configuredClassLocations")).isEmpty();
        assertThat(parser.get("configurationWarnings").toString())
            .contains("No class locations were found");
    }

    @Test
    @DisplayName("an unknown logFormat answers INVALID_REQUEST")
    void unknown_log_format_is_rejected() throws Exception {
        String workspaceId = createWorkspace("format-unknown-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            configuration("logFormat", List.of("zing"))
        );

        assertError(response, 400, "INVALID_REQUEST");
        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("a missing or blank logFormat answers INVALID_REQUEST")
    void missing_or_blank_log_format_is_rejected() throws Exception {
        String workspaceId = createWorkspace("format-missing-" + UUID.randomUUID());

        Map<String, List<String>> withoutLogFormat = new HashMap<>(defaultConfiguration());
        withoutLogFormat.remove("logFormat");

        HttpResponse<String> missing = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            withoutLogFormat
        );

        HttpResponse<String> blank = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            configuration("logFormat", List.of(" "))
        );

        assertError(missing, 400, "INVALID_REQUEST");
        assertError(blank, 400, "INVALID_REQUEST");
        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("a known format without a registered parser fails with INVALID_LOG")
    void unregistered_log_format_fails_parsing() throws Exception {
        String workspaceId = createWorkspace("format-j9-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            configuration("logFormat", List.of("j9"))
        );

        assertError(response, 422, "INVALID_LOG");
    }

    @Test
    @DisplayName("explicit logFormat=hotspot parses like the default")
    void explicit_hotspot_log_format_parses() throws Exception {
        String workspaceId = createWorkspace("format-hotspot-" + UUID.randomUUID());

        HttpResponse<String> response = postMultipart(
            "/workspaces/" + workspaceId + "/sessions",
            "hotspot.log",
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "test",
            configuration("logFormat", List.of("hotspot"))
        );

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(jsonBody(response).get("state").asText()).isEqualTo("DONE");
    }

    @Test
    @DisplayName("oversized multipart requests are rejected without creating a session or leaking uploads")
    void oversized_multipart_is_rejected_without_leaking_uploads() throws Exception {
        String workspaceId = createWorkspace("oversize-" + UUID.randomUUID());
        Path uploads = SessionService.temporaryUploadDirectory();
        Set<Path> before = filesIn(uploads);

        Path payload = tempDir.resolve("oversized.bin");
        try (var file = new java.io.RandomAccessFile(payload.toFile(), "rw")) {
            file.setLength(100L * 1024 * 1024 + 1);
        }

        String boundary = "oversize-" + UUID.randomUUID();
        String header = "--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"log\"; filename=\"large.log\"\r\n"
            + "Content-Type: application/octet-stream\r\n\r\n";

        HttpRequest request = request("/workspaces/" + workspaceId + "/sessions")
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString(header),
                HttpRequest.BodyPublishers.ofFile(payload),
                HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n")
            ))
            .build();

        try (WatchService watcher = FileSystems.getDefault().newWatchService()) {
            uploads.register(
                watcher,
                StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_DELETE
            );

            HttpResponse<String> response = send(request);

            assertError(response, 413, "PAYLOAD_TOO_LARGE");
            assertThat(jsonBody(response).get("message").asText())
                .isEqualTo("Uploaded file exceeds the allowed size");
            assertThat(listSessions(workspaceId)).isEmpty();

            awaitDirectoryContents(uploads, before, watcher);
        }
    }

    private static Set<Path> filesIn(Path directory) throws Exception {
        try (var paths = Files.list(directory)) {
            return paths.collect(Collectors.toSet());
        }
    }

    @Test
    @DisplayName("missing log part returns INVALID_REQUEST")
    void missing_log_part_is_rejected() throws Exception {
        String workspaceId = createWorkspace("nopart-" + UUID.randomUUID());

        assertError(
            postEmpty("/workspaces/" + workspaceId + "/sessions"),
            400,
            "INVALID_REQUEST"
        );
    }

    @Test
    @DisplayName("each create-and-upload request creates a new session")
    void each_upload_creates_a_new_session() throws Exception {
        String workspaceId = createWorkspace("done-" + UUID.randomUUID());

        String first = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "a.log",
            "test"
        );
        String second = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "b.log",
            "test"
        );

        assertThat(first).isNotEqualTo(second);
        assertThat(listSessions(workspaceId)).hasSize(2);
    }

    @Test
    @DisplayName("session name from form field overrides filename")
    void session_name_from_form_field_overrides_filename() throws Exception {
        String workspaceId = createWorkspace("name-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "hotspot.log",
            "my-session"
        );

        HttpResponse<String> response = get(parserInfoPath(workspaceId, sessionId));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(jsonBody(response).get("parserInfo").get("logFile").asText())
            .isEqualTo("hotspot.log");

        JsonNode sessions = listSessions(workspaceId);
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).get("name").asText()).isEqualTo("my-session");
    }

    @Test
    @DisplayName("session name is required")
    void session_name_is_required() throws Exception {
        String workspaceId = createWorkspace("noname-" + UUID.randomUUID());

        assertError(
            postMultipart(
                "/workspaces/" + workspaceId + "/sessions",
                "hotspot.log",
                MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
                null
            ),
            400,
            "INVALID_REQUEST"
        );

        assertError(
            postMultipart(
                "/workspaces/" + workspaceId + "/sessions",
                "hotspot.log",
                MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
                "   "
            ),
            400,
            "INVALID_REQUEST"
        );

        assertThat(listSessions(workspaceId)).isEmpty();
    }

    @Test
    @DisplayName("session deletion removes persisted report files")
    void session_deletion_removes_persisted_files() throws Exception {
        String workspaceId = createWorkspace("delfiles-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "a.log",
            "test"
        );

        assertThat(reportPath(sessionId)).exists();

        assertThat(delete(
            "/workspaces/" + workspaceId + "/sessions/" + sessionId
        ).statusCode()).isEqualTo(204);

        assertThat(storeRoot.resolve(sessionId)).doesNotExist();
        assertError(
            get(parserInfoPath(workspaceId, sessionId)),
            404,
            "SESSION_NOT_FOUND"
        );
    }

    @Test
    @DisplayName("workspace deletion removes its session files only")
    void workspace_deletion_removes_its_session_files() throws Exception {
        String workspaceId = createWorkspace("wsdel-" + UUID.randomUUID());
        String otherId = createWorkspace("wsdel-other-" + UUID.randomUUID());

        String sessionId = createSessionAndUpload(
            workspaceId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "a.log",
            "test"
        );
        String otherSession = createSessionAndUpload(
            otherId,
            MINIMAL_LOG.getBytes(StandardCharsets.UTF_8),
            "b.log",
            "test"
        );

        assertThat(delete("/workspaces/" + workspaceId).statusCode()).isEqualTo(204);

        assertThat(storeRoot.resolve(sessionId)).doesNotExist();
        assertThat(reportPath(otherSession)).exists();
        assertThat(listSessions(workspaceId)).isEmpty();

        JsonNode remaining = listSessions(otherId);
        assertThat(remaining).hasSize(1);
        assertThat(remaining.get(0).get("id").asText()).isEqualTo(otherSession);
        assertThat(remaining.get(0).get("state").asText()).isEqualTo("DONE");
    }
}
