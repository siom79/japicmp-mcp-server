package com.github.siom79.japicmp.mcp.web;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.siom79.japicmp.mcp.config.JApiCmpProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Limits the MCP requests (HTTP POST) per minute and client (see {@link ClientKey}). Long-lived GET streams are
 * not counted.
 */
@Component
@ConditionalOnWebApplication
public class RateLimitFilter extends OncePerRequestFilter {

    private final int requestsPerMinute;
    // an idle bucket is full again after one minute, so evicting it then loses no state
    private final Cache<String, TokenBucket> bucketsByClient = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(1))
            .maximumSize(100_000)
            .build();

    public RateLimitFilter(JApiCmpProperties properties) {
        this.requestsPerMinute = properties.rateLimit().requestsPerMinute();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return requestsPerMinute <= 0 || !"POST".equals(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.nanoTime();
        String client = ClientKey.of(request.getRemoteAddr());
        TokenBucket bucket = bucketsByClient.get(client, key -> new TokenBucket(requestsPerMinute, now));
        long nanosUntilAllowed = bucket.acquire(now);
        if (nanosUntilAllowed == 0) {
            chain.doFilter(request, response);
        } else {
            rejectTooManyRequests(response, nanosUntilAllowed);
        }
    }

    private void rejectTooManyRequests(HttpServletResponse response, long nanosUntilAllowed) throws IOException {
        long retryAfterSeconds = Math.ceilDiv(nanosUntilAllowed, TimeUnit.SECONDS.toNanos(1));
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        response.setContentType("text/plain");
        response.getWriter().write("Too many requests: at most " + requestsPerMinute + " requests per minute are allowed");
    }
}
