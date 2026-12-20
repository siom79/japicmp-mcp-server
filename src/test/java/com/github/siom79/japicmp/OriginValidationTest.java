package com.github.siom79.japicmp;

import com.github.siom79.japicmp.mcp.McpServerApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

class OriginValidationTest {

    private static ConfigurableApplicationContext server;
    private static URI mcpEndpoint;

    @BeforeAll
    static void startServer() {
        server = SpringApplication.run(McpServerApplication.class,
                "--spring.profiles.active=http",
                "--server.port=0",
                "--japicmp.allowed-origins=https://app.example.com");
        int port = ((WebServerApplicationContext) server).getWebServer().getPort();
        mcpEndpoint = URI.create("http://127.0.0.1:" + port + "/mcp");
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void rejectsUnknownOrigin() throws Exception {
        assertThat(initializeWithHeaders("Origin", "https://evil.example.com")).isEqualTo(403);
    }

    @Test
    void acceptsAllowedOrigin() throws Exception {
        assertThat(initializeWithHeaders("Origin", "https://app.example.com")).isEqualTo(200);
    }

    @Test
    void acceptsRequestWithoutOrigin() throws Exception {
        assertThat(initializeWithHeaders()).isEqualTo(200);
    }

    private static int initializeWithHeaders(String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(mcpEndpoint)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18",
                        "capabilities":{},"clientInfo":{"name":"test","version":"1"}}}"""));
        if (headers.length > 0) {
            request.headers(headers);
        }
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
        }
    }
}
