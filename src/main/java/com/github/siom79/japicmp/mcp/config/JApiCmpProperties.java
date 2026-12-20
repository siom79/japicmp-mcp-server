package com.github.siom79.japicmp.mcp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.net.URI;
import java.time.Duration;
import java.util.List;

@ConfigurationProperties("japicmp")
public record JApiCmpProperties(
        URI mavenRepositoryUrl,
        int maxConcurrentComparisons,
        Duration comparisonQueueTimeout,
        List<String> allowedOrigins,
        RateLimit rateLimit,
        Download download,
        Cache cache) {

    public record RateLimit(int requestsPerMinute) {
    }

    public record Download(Duration connectTimeout, Duration requestTimeout, DataSize maxJarSize) {
    }

    public record Cache(DataSize jarsMaxSize, DataSize reportsMaxSize, Duration expireAfterAccess) {
    }
}
