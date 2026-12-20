package com.github.siom79.japicmp.mcp.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * In-memory caches. Released artifacts on Maven Central are immutable, so cached entries never become stale
 * and only need to be evicted to bound the memory usage.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String JARS = "jars";
    public static final String REPORTS = "reports";

    @Bean
    CacheManager cacheManager(JApiCmpProperties properties) {
        JApiCmpProperties.Cache cache = properties.cache();
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        // an empty set of cache names disables the creation of further caches on demand
        cacheManager.setCacheNames(Set.of());
        cacheManager.registerCustomCache(JARS, Caffeine.newBuilder()
                .maximumWeight(cache.jarsMaxSize().toBytes())
                .weigher(CacheConfig::byteSize)
                .expireAfterAccess(cache.expireAfterAccess())
                .build());
        cacheManager.registerCustomCache(REPORTS, Caffeine.newBuilder()
                .maximumWeight(cache.reportsMaxSize().toBytes())
                .weigher(CacheConfig::byteSize)
                .expireAfterAccess(cache.expireAfterAccess())
                .build());
        return cacheManager;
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
