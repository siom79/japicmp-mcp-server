package com.github.siom79.japicmp.mcp.config;

import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * In-memory caches. Released artifacts on Maven Central are immutable, so cached entries never become stale
 * and only need to be evicted to bound the memory usage.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String JARS = "jars";
    public static final String REPORTS = "reports";

    /**
     * Loading a value means downloading and comparing JARs, which can take minutes. A synchronous Caffeine cache
     * would run the loader inside {@code ConcurrentHashMap.compute} and block every other key in the same hash bin
     * for that time. The asynchronous cache only stores a future under the lock and loads on a virtual thread;
     * concurrent requests for the same key still share one load.
     */
    private static final Executor LOADER_THREADS = Thread::startVirtualThread;

    @Bean
    CacheManager cacheManager(JApiCmpProperties properties) {
        JApiCmpProperties.Cache cache = properties.cache();
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        // an empty set of cache names disables the creation of further caches on demand
        cacheManager.setCacheNames(Set.of());
        cacheManager.registerCustomCache(JARS, sizeBoundedCache(cache.jarsMaxSize(), cache.expireAfterAccess()));
        cacheManager.registerCustomCache(REPORTS, sizeBoundedCache(cache.reportsMaxSize(), cache.expireAfterAccess()));
        return cacheManager;
    }

    private static AsyncCache<Object, Object> sizeBoundedCache(DataSize maxSize, Duration expireAfterAccess) {
        return Caffeine.newBuilder()
                .executor(LOADER_THREADS)
                .maximumWeight(maxSize.toBytes())
                .weigher(CacheConfig::byteSize)
                .expireAfterAccess(expireAfterAccess)
                .buildAsync();
    }

    private static int byteSize(Object key, Object value) {
        return switch (value) {
            case byte[] bytes -> bytes.length;
            // a char needs up to two bytes on the heap
            case String text -> (int) Math.min(Integer.MAX_VALUE, 2L * text.length());
            default -> 1;
        };
    }
}
