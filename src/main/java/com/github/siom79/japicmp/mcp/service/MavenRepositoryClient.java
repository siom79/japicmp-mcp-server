package com.github.siom79.japicmp.mcp.service;

import com.github.siom79.japicmp.mcp.config.CacheConfig;
import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class MavenRepositoryClient {

    private static final Logger log = LoggerFactory.getLogger(MavenRepositoryClient.class);

    private final HttpClient httpClient;
    private final URI repositoryUrl;
    private final Duration requestTimeout;
    private final int maxJarSize;

    public MavenRepositoryClient(JApiCmpProperties properties) {
        JApiCmpProperties.Download download = properties.download();
        // the default ProxySelector honours the http(s).proxyHost system properties like URL.openStream() did
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(download.connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .proxy(ProxySelector.getDefault())
                .build();
        this.repositoryUrl = properties.mavenRepositoryUrl();
        this.requestTimeout = download.requestTimeout();
        this.maxJarSize = Math.toIntExact(download.maxJarSize().toBytes());
    }

    @Cacheable(cacheNames = CacheConfig.JARS, sync = true)
    public byte[] downloadJar(MavenArtifact artifact) {
        URI url = repositoryUrl.resolve(artifact.jarPath());
        log.debug("Downloading {}", url);
        try {
            HttpResponse<InputStream> response = httpClient.send(
                    HttpRequest.newBuilder(url).timeout(requestTimeout).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                requireSuccess(response.statusCode(), url);
                byte[] jar = readLimited(body, url);
                log.debug("Downloaded {} bytes from {}", jar.length, url);
                return jar;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to download artifact: " + url, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Download interrupted: " + url, e);
        }
    }

    private static void requireSuccess(int statusCode, URI url) {
        if (statusCode == 404) {
            throw new IllegalArgumentException("Artifact not found in Maven repository: " + url);
        }
        if (statusCode != 200) {
            throw new IllegalStateException("Failed to download artifact (HTTP " + statusCode + "): " + url);
        }
    }

    private byte[] readLimited(InputStream body, URI url) throws IOException {
        byte[] jar = body.readNBytes(maxJarSize + 1);
        if (jar.length > maxJarSize) {
            throw new IllegalArgumentException("Artifact exceeds the maximum size of " + maxJarSize + " bytes: " + url);
        }
        return jar;
    }
}
