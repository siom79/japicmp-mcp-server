package com.github.siom79.japicmp.mcp.service;

import com.github.siom79.japicmp.mcp.config.CacheConfig;
import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class MavenRepositoryClient {

    private static final Logger log = LoggerFactory.getLogger(MavenRepositoryClient.class);

    private final HttpClient httpClient;
    private final URI repositoryUrl;
    private final Duration requestTimeout;
    private final long maxJarSize;

    public MavenRepositoryClient(JApiCmpProperties properties) {
        JApiCmpProperties.Download download = properties.download();
        // the default ProxySelector honours the http(s).proxyHost system properties like URL.openStream() did
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(download.connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .proxy(ProxySelector.getDefault())
                .build();
        this.repositoryUrl = withTrailingSlash(properties.mavenRepositoryUrl());
        this.requestTimeout = download.requestTimeout();
        this.maxJarSize = download.maxJarSize().toBytes();
    }

    @Cacheable(cacheNames = CacheConfig.JARS, sync = true)
    public byte[] downloadJar(MavenArtifact artifact) {
        URI url = jarUrl(artifact);
        log.debug("Downloading {}", url);
        HttpResponse<byte[]> response = send(url);
        requireSuccess(response.statusCode(), url);
        log.debug("Downloaded {} bytes from {}", response.body().length, url);
        return response.body();
    }

    /**
     * Appends the path instead of using {@link URI#resolve}, which would read a path starting with "//" as
     * another host, so the download cannot leave the repository's host even if a coordinate slipped through.
     */
    private URI jarUrl(MavenArtifact artifact) {
        return URI.create(repositoryUrl + artifact.jarPath());
    }

    /**
     * {@link HttpRequest.Builder#timeout} only covers the time until the response headers arrive, so the timeout
     * for the whole download including the body is enforced on the future.
     */
    private HttpResponse<byte[]> send(URI url) {
        CompletableFuture<HttpResponse<byte[]>> download =
                httpClient.sendAsync(HttpRequest.newBuilder(url).GET().build(), this::limitedBody);
        try {
            return download.get(requestTimeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            download.cancel(true);
            throw new IllegalStateException("Download timed out after " + requestTimeout.toSeconds() + " seconds: " + url, e);
        } catch (InterruptedException e) {
            download.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Download interrupted: " + url, e);
        } catch (ExecutionException e) {
            IOException cause = e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
            throw new UncheckedIOException("Failed to download artifact: " + url + " (" + cause.getMessage() + ")", cause);
        }
    }

    /**
     * Aborts the download as soon as the body exceeds the maximum size; bodies of error responses are discarded.
     */
    private HttpResponse.BodySubscriber<byte[]> limitedBody(HttpResponse.ResponseInfo response) {
        return response.statusCode() == 200
                ? HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), maxJarSize).apply(response)
                : HttpResponse.BodySubscribers.replacing(new byte[0]);
    }

    private static void requireSuccess(int statusCode, URI url) {
        if (statusCode == 404) {
            throw new IllegalArgumentException("Artifact not found in Maven repository: " + url);
        }
        if (statusCode != 200) {
            throw new IllegalStateException("Failed to download artifact (HTTP " + statusCode + "): " + url);
        }
    }

    /**
     * The JAR path is appended directly, so the repository URL needs to end with a slash.
     */
    private static URI withTrailingSlash(URI url) {
        return url.toString().endsWith("/") ? url : URI.create(url + "/");
    }
}
