package com.github.siom79.japicmp.mcp.service;

import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class MavenRepositoryClientTest {

    private static final int MAX_JAR_SIZE = 100;

    private final CountDownLatch testFinished = new CountDownLatch(1);
    private HttpServer repository;

    @BeforeEach
    void startRepository() throws IOException {
        repository = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serve("/maven2/g/a/1/a-1.jar", MAX_JAR_SIZE);
        serve("/maven2/g/a/2/a-2.jar", MAX_JAR_SIZE + 1);
        repository.createContext("/maven2/g/a/3/a-3.jar", exchange -> {
            exchange.sendResponseHeaders(200, MAX_JAR_SIZE);
            exchange.getResponseBody().write(1);
            exchange.getResponseBody().flush();
            awaitTestFinished();
            exchange.close();
        });
        repository.start();
    }

    @AfterEach
    void stopRepository() {
        testFinished.countDown();
        repository.stop(0);
    }

    @Test
    void downloadsJarWithAndWithoutTrailingSlashInRepositoryUrl() {
        MavenArtifact artifact = new MavenArtifact("g", "a", "1");

        assertThat(client("/maven2/").downloadJar(artifact)).hasSize(MAX_JAR_SIZE);
        assertThat(client("/maven2").downloadJar(artifact)).hasSize(MAX_JAR_SIZE);
    }

    @Test
    void rejectsTooLargeJar() {
        assertThatThrownBy(() -> client("/maven2/").downloadJar(new MavenArtifact("g", "a", "2")))
                .hasMessageContaining("exceeds");
    }

    @Test
    void timesOutWhenTheBodyStalls() {
        assertThatThrownBy(() -> client("/maven2/").downloadJar(new MavenArtifact("g", "a", "3")))
                .hasMessageContaining("timed out");
    }

    private MavenRepositoryClient client(String path) {
        URI url = URI.create("http://127.0.0.1:" + repository.getAddress().getPort() + path);
        var download = new JApiCmpProperties.Download(
                Duration.ofSeconds(1), Duration.ofSeconds(1), DataSize.ofBytes(MAX_JAR_SIZE));
        return new MavenRepositoryClient(new JApiCmpProperties(url, 1, null, null, null, download, null));
    }

    private void serve(String path, int size) {
        repository.createContext(path, exchange -> {
            exchange.sendResponseHeaders(200, size);
            exchange.getResponseBody().write(new byte[size]);
            exchange.close();
        });
    }

    private void awaitTestFinished() {
        try {
            testFinished.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
