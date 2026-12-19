package com.github.siom79.japicmp;

import com.github.siom79.japicmp.mcp.McpServerApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitTest {

    private static final int REQUESTS_PER_MINUTE = 3;

    private static ConfigurableApplicationContext server;
    private static URI mcpEndpoint;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeAll
    static void startServer() {
        server = SpringApplication.run(McpServerApplication.class,
                "--spring.profiles.active=http",
                "--server.port=0",
                "--japicmp.rate-limit.requests-per-minute=" + REQUESTS_PER_MINUTE);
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
    void rejectsRequestsAboveTheLimitPerMinute() throws Exception {
        List<HttpResponse<String>> responses = new ArrayList<>();
        for (int i = 0; i <= REQUESTS_PER_MINUTE; i++) {
            responses.add(postInitialize());
        }

        assertThat(responses.subList(0, REQUESTS_PER_MINUTE))
                .extracting(HttpResponse::statusCode)
                .allMatch(status -> status == 200);
        HttpResponse<String> rejected = responses.getLast();
        assertThat(rejected.statusCode()).isEqualTo(429);
        assertThat(rejected.headers().firstValueAsLong("Retry-After").orElseThrow()).isBetween(1L, 60L);
    }

    private HttpResponse<String> postInitialize() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(mcpEndpoint)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18",
                        "capabilities":{},"clientInfo":{"name":"test","version":"1"}}}"""))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
