package com.dsavisualizer;

import com.dsavisualizer.repository.AlgorithmArtifactRepository;
import com.dsavisualizer.repository.LearningHistoryRepository;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Whole Spring flow over real HTTP against a stub of the Node AI service. */
@SpringBootTest
@AutoConfigureMockMvc
class VisualizationIntegrationTests {

    private static final String SUCCESS = """
            {"success":true,"requestId":"r","artifact":{
              "approach":{"title":"Bubble sort","explanation":"Swap neighbours"},
              "pseudocode":"repeat until sorted",
              "sourceCode":{"language":"java","code":"void sort(int[] a) {}"},
              "timeComplexity":{"value":"O(n^2) in the average and worst case, O(n) when already sorted","explanation":"Nested loops"},
              "spaceComplexity":{"value":"O(1)","explanation":"In place"},
              "visualizationScript":{"library":"d3","language":"javascript","code":"x","html":"<html></html>"}},
             "metadata":{"provider":"openai","model":"gpt-4o-mini","promptVersion":"1","generatedAt":"2026-01-01T00:00:00Z"}}
            """;

    private record Call(String authorization, String body) {}

    private static final List<Call> CALLS = new CopyOnWriteArrayList<>();
    private static volatile int nodeStatus;
    private static volatile String nodeBody;
    private static volatile long nodeDelayMs;
    private static final HttpServer NODE = startNodeStub();

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AlgorithmArtifactRepository artifacts;
    @Autowired LearningHistoryRepository histories;

    private static HttpServer startNodeStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task);
                thread.setDaemon(true);
                return thread;
            }));
            server.createContext("/api/v1/ai/generate", exchange -> {
                CALLS.add(new Call(
                        exchange.getRequestHeaders().getFirst("Authorization"),
                        new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
                try {
                    Thread.sleep(nodeDelayMs);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                byte[] body = nodeBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(nodeStatus, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void nodeProperties(DynamicPropertyRegistry registry) {
        registry.add("app.node-ai.base-url", () -> "http://localhost:" + NODE.getAddress().getPort());
        registry.add("app.node-ai.service-secret", () -> "shared-secret");
        registry.add("app.node-ai.read-timeout", () -> "1s");
    }

    @AfterAll
    static void stopNode() {
        NODE.stop(0);
    }

    @BeforeEach
    void reset() {
        histories.deleteAll();
        artifacts.deleteAll();
        CALLS.clear();
        nodeStatus = 200;
        nodeBody = SUCCESS;
        nodeDelayMs = 0;
    }

    @Test
    void missOnFirstRequestThenHitForAnyUser() throws Exception {
        String first = """
                {"query":"Explain Bubble Sort","inputData":{"array":[5,3,8],"order":"asc"}}""";
        // Same request apart from case, whitespace and key order
        String second = """
                {"query":" explain  bubble sort ","inputData":{"order":"asc","array":[5,3,8]}}""";

        JsonNode generated = json(generate(register(), first).andExpect(status().isOk()));
        JsonNode reused = json(generate(register(), second).andExpect(status().isOk()));

        assertThat(CALLS).hasSize(1);
        assertThat(CALLS.getFirst().authorization()).isEqualTo("Bearer shared-secret");
        JsonNode sent = objectMapper.readTree(CALLS.getFirst().body());
        assertThat(sent.get("requestType").asString()).isEqualTo("ALGORITHM");
        assertThat(sent.at("/inputData/array/0").asInt()).isEqualTo(5);
        assertThat(sent.at("/requirements/visualizationScript").asBoolean()).isTrue();

        assertThat(generated.get("cached").asBoolean()).isFalse();
        assertThat(reused.get("cached").asBoolean()).isTrue();
        assertThat(reused.get("artifactId")).isEqualTo(generated.get("artifactId"));
        assertThat(reused.get("artifact")).isEqualTo(generated.get("artifact"));
        assertThat(generated.get("artifact")).isEqualTo(objectMapper.readTree(SUCCESS).get("artifact"));
        assertThat(histories.count()).isEqualTo(2);
    }

    @Test
    void leavesOutAbsentInputDataAndDisabledSections() throws Exception {
        generate(register(), """
                {"query":"dfs","includeExplanation":false}""").andExpect(status().isOk());

        JsonNode sent = objectMapper.readTree(CALLS.getFirst().body());
        assertThat(sent.has("inputData")).isFalse();
        assertThat(sent.at("/requirements/approach").asBoolean()).isFalse();
        assertThat(sent.at("/requirements/pseudocode").asBoolean()).isTrue();
    }

    @Test
    void requiresLoginAndValidInput() throws Exception {
        mockMvc.perform(post("/api/visualizations/generate")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"query\":\"dfs\"}"))
                .andExpect(status().isUnauthorized());

        generate(register(), "{\"query\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        assertThat(CALLS).isEmpty();
    }

    @Test
    void translatesNodeErrorsAndStoresNothing() throws Exception {
        String token = register();

        assertNodeError(token, 400, "VALIDATION_ERROR", 400, "VALIDATION_ERROR");
        assertNodeError(token, 401, "UNAUTHORIZED", 502, "AI_SERVICE_ERROR");
        assertNodeError(token, 502, "AUTH_FAILED", 502, "AI_SERVICE_ERROR");
        assertNodeError(token, 503, "AI_SERVICE_UNAVAILABLE", 503, "AI_SERVICE_UNAVAILABLE");
        assertNodeError(token, 504, "AI_SERVICE_UNAVAILABLE", 504, "AI_SERVICE_TIMEOUT");

        nodeStatus = 200;
        nodeBody = "not json";
        generate(token, "{\"query\":\"dfs\"}").andExpect(status().isBadGateway());

        assertThat(artifacts.count()).isZero();
        assertThat(histories.count()).isZero();
    }

    @Test
    void simultaneousIdenticalRequestsShareOneArtifact() throws Exception {
        nodeDelayMs = 500; // both requests miss the cache before either one stores
        String token = register();
        Callable<JsonNode> call = () ->
                json(generate(token, "{\"query\":\"dfs\"}").andExpect(status().isOk()));

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<JsonNode> a = pool.submit(call);
            Future<JsonNode> b = pool.submit(call);
            assertThat(a.get().get("artifactId").isNumber()).isTrue();
            assertThat(a.get().get("artifactId")).isEqualTo(b.get().get("artifactId"));
        }

        assertThat(CALLS).hasSize(2);
        assertThat(artifacts.count()).isEqualTo(1);
    }

    @Test
    void slowNodeBecomesGatewayTimeout() throws Exception {
        nodeDelayMs = 2000;
        generate(register(), "{\"query\":\"dfs\"}")
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error.code").value("AI_SERVICE_TIMEOUT"));
    }

    @Test
    void testPageIsPublic() throws Exception {
        mockMvc.perform(get("/index.html")).andExpect(status().isOk());
    }

    @Test
    void frontendOriginMayCallTheApi() throws Exception {
        mockMvc.perform(options("/api/visualizations/generate")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    private void assertNodeError(String token, int fromNode, String nodeCode,
                                 int expected, String expectedCode) throws Exception {
        nodeStatus = fromNode;
        nodeBody = """
                {"success":false,"requestId":"r","error":{"code":"%s","message":"m"}}""".formatted(nodeCode);
        generate(token, "{\"query\":\"dfs\"}")
                .andExpect(status().is(expected))
                .andExpect(jsonPath("$.error.code").value(expectedCode));
    }

    private ResultActions generate(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/visualizations/generate")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String register() throws Exception {
        String body = """
                {"name":"Test","email":"%s@example.com","password":"password123"}"""
                .formatted(UUID.randomUUID());
        return json(mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()))
                .get("accessToken").asString();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
