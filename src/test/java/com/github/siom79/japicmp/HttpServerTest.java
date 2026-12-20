package com.github.siom79.japicmp;

import com.github.siom79.japicmp.mcp.McpServerApplication;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.cache.CacheManager;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.siom79.japicmp.mcp.config.CacheConfig.JARS;
import static com.github.siom79.japicmp.mcp.config.CacheConfig.REPORTS;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test for the HTTP mode (profile {@code http}).
 * <p>
 * The server downloads the artifacts from a local fake Maven repository that serves the japicmp JARs from
 * {@code target/test-jars} and counts the downloads, so the test runs offline and can observe the caches.
 */
class HttpServerTest {

    private static final String OLD_VERSION = System.getProperty("japicmp.test.oldVersion");
    private static final String NEW_VERSION = System.getProperty("japicmp.test.newVersion");
    private static final Path OLD_JAR = Path.of(System.getProperty("japicmp.test.oldJar"));
    private static final Path NEW_JAR = Path.of(System.getProperty("japicmp.test.newJar"));

    private static final AtomicInteger downloads = new AtomicInteger();
    private static HttpServer mavenRepository;
    private static ConfigurableApplicationContext server;
    private static McpSyncClient client;

    @BeforeAll
    static void startServer() throws IOException {
        mavenRepository = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mavenRepository.createContext("/maven2/", HttpServerTest::serveJar);
        mavenRepository.start();

        server = SpringApplication.run(McpServerApplication.class,
                "--spring.profiles.active=http",
                "--server.port=0",
                "--japicmp.maven-repository-url=http://127.0.0.1:" + mavenRepository.getAddress().getPort() + "/maven2/");
        int port = ((WebServerApplicationContext) server).getWebServer().getPort();

        client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port).build())
                .requestTimeout(Duration.ofSeconds(120))
                .build();
        client.initialize();
    }

    @AfterAll
    static void stopServer() {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }
        if (mavenRepository != null) {
            mavenRepository.stop(0);
        }
    }

    @BeforeEach
    void clearCaches() {
        clearCache(JARS);
        clearCache(REPORTS);
        downloads.set(0);
    }

    @Test
    void offersOnlyMavenArtifactComparison() {
        assertThat(client.listTools().tools())
                .extracting(McpSchema.Tool::name)
                .containsExactly("compareJavaApi");
    }

    @Test
    void repeatedComparisonIsServedFromReportCache() {
        String first = compareJapicmpVersions(false, false);
        clearCache(JARS);
        String second = compareJapicmpVersions(false, false);

        assertThat(first)
                .contains("Compatibility Report")
                .contains("version `" + NEW_VERSION + "`")
                .contains("previous version `" + OLD_VERSION + "`");
        assertThat(second).isEqualTo(first);
        assertThat(downloads).hasValue(2);
    }

    @Test
    void comparisonWithOtherFilterReusesCachedJars() {
        String full = compareJapicmpVersions(false, false);
        String onlyIncompatible = compareJapicmpVersions(true, true);

        assertThat(onlyIncompatible).isNotEqualTo(full);
        assertThat(downloads).hasValue(2);
    }

    @Test
    void rejectsCoordinatesThatLeaveTheArtifactDirectory() {
        var result = callCompareJavaApi(Map.of("oldVersion", ".."));

        assertThat(result.isError()).isTrue();
        assertThat(downloads).hasValue(0);
    }

    @Test
    void rejectsGroupIdThatWouldRedirectTheDownloadToAnotherHost() {
        var result = callCompareJavaApi(Map.of("oldGroupId", ".", "oldArtifactId", "internal-host"));

        assertThat(result.isError()).isTrue();
        assertThat(((McpSchema.TextContent) result.content().getFirst()).text()).contains("Invalid groupId");
    }

    @Test
    void reportsMissingArtifact() {
        var result = callCompareJavaApi(Map.of("oldVersion", "0.0.1"));

        assertThat(result.isError()).isTrue();
        assertThat(((McpSchema.TextContent) result.content().getFirst()).text()).contains("not found");
    }

    private static void clearCache(String name) {
        server.getBean(CacheManager.class).getCache(name).clear();
    }

    private String compareJapicmpVersions(boolean onlyModified, boolean onlyBinaryIncompatible) {
        var result = callCompareJavaApi(Map.of(
                "onlyModified", onlyModified,
                "onlyBinaryIncompatible", onlyBinaryIncompatible));
        assertThat(result.isError()).as("tool call failed: %s", result.content()).isNotEqualTo(Boolean.TRUE);
        return ((McpSchema.TextContent) result.content().getFirst()).text();
    }

    private McpSchema.CallToolResult callCompareJavaApi(Map<String, Object> overrides) {
        Map<String, Object> arguments = new HashMap<>(Map.of(
                "oldGroupId", "com.github.siom79.japicmp",
                "oldArtifactId", "japicmp",
                "oldVersion", OLD_VERSION,
                "newGroupId", "com.github.siom79.japicmp",
                "newArtifactId", "japicmp",
                "newVersion", NEW_VERSION,
                "onlyModified", false,
                "onlyBinaryIncompatible", false));
        arguments.putAll(overrides);
        return client.callTool(McpSchema.CallToolRequest.builder("compareJavaApi").arguments(arguments).build());
    }

    private static void serveJar(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        Path jar = path.endsWith("/japicmp-" + OLD_VERSION + ".jar") ? OLD_JAR
                : path.endsWith("/japicmp-" + NEW_VERSION + ".jar") ? NEW_JAR
                : null;
        if (jar == null) {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
            return;
        }
        downloads.incrementAndGet();
        byte[] content = Files.readAllBytes(jar);
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream body = exchange.getResponseBody()) {
            body.write(content);
        }
    }
}
