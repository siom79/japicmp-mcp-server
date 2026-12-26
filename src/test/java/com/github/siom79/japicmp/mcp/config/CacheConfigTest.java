package com.github.siom79.japicmp.mcp.config;

import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class CacheConfigTest {

    @Test
    void limitsTheTotalSizeOfTheReports() {
        var cacheProperties = new JApiCmpProperties.Cache(
                DataSize.ofBytes(1000), DataSize.ofBytes(1000), Duration.ofHours(1));
        var reports = new CacheConfig()
                .cacheManager(new JApiCmpProperties(null, 1, null, null, null, null, cacheProperties))
                .getCache(CacheConfig.REPORTS);

        for (int i = 0; i < 10; i++) {
            reports.put(i, "x".repeat(200));
        }

        Cache<?, ?> nativeCache = (Cache<?, ?>) reports.getNativeCache();
        nativeCache.cleanUp();
        assertThat(nativeCache.estimatedSize()).isEqualTo(2);
    }
}
