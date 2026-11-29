package com.github.siom79.japicmp;

import com.github.siom79.japicmp.mcp.McpServerApplication;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test for the MCP stdio API.
 * <p>
 * Starts the MCP server from the test classpath as a subprocess and talks to it via the MCP protocol.
 * {@code compareJavaApi} downloads the configured versions from Maven Central (network access required).
 * The japicmp JARs it compares are downloaded by the maven-dependency-plugin into {@code target/test-jars};
 * their versions are set by the {@code japicmp.test.oldVersion} / {@code japicmp.test.newVersion} properties in the pom.
 */
class CompareJapicmpVersionsTest {

    private static final String OLD_VERSION = requiredProperty("japicmp.test.oldVersion");
    private static final String NEW_VERSION = requiredProperty("japicmp.test.newVersion");
    private static final Path OLD_JAR = Path.of(requiredProperty("japicmp.test.oldJar"));
    private static final Path NEW_JAR = Path.of(requiredProperty("japicmp.test.newJar"));

    private static McpSyncClient client;

    @BeforeAll
    static void startServer() {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var transport = new StdioClientTransport(
                ServerParameters.builder(java)
                        .args("-cp", System.getProperty("java.class.path"), McpServerApplication.class.getName())
                        .build(),
                McpJsonDefaults.getMapper());
        client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(120))
                .build();
        client.initialize();
    }

    @AfterAll
    static void stopServer() {
        if (client != null) {
            client.close();
        }
    }

    @Test
    void listsBothTools() {
        assertThat(client.listTools().tools())
                .extracting(McpSchema.Tool::name)
                .contains("compareJavaApi", "compareLocalJars");
    }

    @Test
    void compareLocalJars() {
        assertThat(OLD_JAR).exists();
        assertThat(NEW_JAR).exists();

        String report = callCompareLocalJars(false, false);

        assertThat(report)
                .contains("Compatibility Report")
                .contains(OLD_JAR.getFileName().toString())
                .contains(NEW_JAR.getFileName().toString());
    }

    @Test
    void compareLocalJarsOnlyBinaryIncompatible() {
        String full = callCompareLocalJars(false, false);
        String onlyIncompatible = callCompareLocalJars(true, true);

        assertThat(onlyIncompatible)
                .contains("Compatibility Report")
                .hasSizeLessThanOrEqualTo(full.length());
    }

    @Test
    void compareJavaApi() {
        String report = callTool("compareJavaApi", Map.of(
                "oldGroupId", "com.github.siom79.japicmp",
                "oldArtifactId", "japicmp",
                "oldVersion", OLD_VERSION,
                "newGroupId", "com.github.siom79.japicmp",
                "newArtifactId", "japicmp",
                "newVersion", NEW_VERSION,
                "onlyModified", false,
                "onlyBinaryIncompatible", false));

        assertThat(report)
                .contains("Compatibility Report")
                .contains("version `" + NEW_VERSION + "`")
                .contains("previous version `" + OLD_VERSION + "`");
    }

    private String callCompareLocalJars(boolean onlyModified, boolean onlyBinaryIncompatible) {
        return callTool("compareLocalJars", Map.of(
                "oldJarPath", OLD_JAR.toAbsolutePath().toString(),
                "newJarPath", NEW_JAR.toAbsolutePath().toString(),
                "onlyModified", onlyModified,
                "onlyBinaryIncompatible", onlyBinaryIncompatible));
    }

    private String callTool(String toolName, Map<String, Object> arguments) {
        var result = client.callTool(McpSchema.CallToolRequest.builder(toolName)
                .arguments(arguments)
                .build());

        assertThat(result.isError())
                .as("tool call %s comparing japicmp %s with %s failed: %s", toolName, OLD_VERSION, NEW_VERSION, result.content())
                .isNotEqualTo(Boolean.TRUE);
        assertThat(result.content()).isNotEmpty();
        return ((McpSchema.TextContent) result.content().getFirst()).text();
    }

    private static String requiredProperty(String name) {
        String value = System.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("System property '" + name + "' is not set — run the tests via Maven (mvn test)");
        }
        return value;
    }
}
