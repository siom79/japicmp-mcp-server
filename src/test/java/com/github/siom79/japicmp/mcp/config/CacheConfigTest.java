package com.github.siom79.japicmp.mcp.config;

import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;

class CacheConfigTest {

    private final org.springframework.cache.Cache reports = new CacheConfig()
            .cacheManager(propertiesWithCacheSize(DataSize.ofBytes(1000)))
            .getCache(CacheConfig.REPORTS);

    @Test
    void limitsTheTotalSizeOfTheReports() {
        for (int i = 0; i < 10; i++) {
            reports.put(i, "x".repeat(200));
        }

        Cache<?, ?> nativeCache = (Cache<?, ?>) reports.getNativeCache();
        nativeCache.cleanUp();
        assertThat(nativeCache.estimatedSize()).isEqualTo(2);
    }

    @Test
    @Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void slowLoadDoesNotBlockOtherKeys() throws Exception {
        CountDownLatch slowLoadStarted = new CountDownLatch(1);
        CountDownLatch finishSlowLoad = new CountDownLatch(1);
        var slowLoad = CompletableFuture.supplyAsync(() -> reports.get("slow", () -> {
            slowLoadStarted.countDown();
            finishSlowLoad.await();
            return "slow";
        }));
        slowLoadStarted.await();

        // enough keys that some of them share the hash bin of the slow one
        for (int i = 0; i < 1000; i++) {
            String key = Integer.toString(i);
            assertThat(reports.get(key, () -> key)).isEqualTo(key);
        }

        finishSlowLoad.countDown();
        assertThat(slowLoad.get()).isEqualTo("slow");
    }

    private static JApiCmpProperties propertiesWithCacheSize(DataSize maxSize) {
        var cacheProperties = new JApiCmpProperties.Cache(maxSize, maxSize, Duration.ofHours(1));
        return new JApiCmpProperties(null, 1, null, null, null, null, cacheProperties);
    }
}
