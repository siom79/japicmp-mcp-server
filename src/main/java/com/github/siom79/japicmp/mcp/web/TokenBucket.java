package com.github.siom79.japicmp.mcp.web;

import java.util.concurrent.TimeUnit;

/**
 * Allows up to {@code requestsPerMinute} requests in a burst and refills continuously at the same rate.
 */
final class TokenBucket {

    private static final long NANOS_PER_MINUTE = TimeUnit.MINUTES.toNanos(1);

    private final int capacity;
    private final double tokensPerNano;
    private double tokens;
    private long lastRefill;

    TokenBucket(int requestsPerMinute, long now) {
        this.capacity = requestsPerMinute;
        this.tokensPerNano = (double) requestsPerMinute / NANOS_PER_MINUTE;
        this.tokens = requestsPerMinute;
        this.lastRefill = now;
    }

    /**
     * @return 0 if the request may pass, otherwise the nanoseconds until the next request would be allowed
     */
    synchronized long acquire(long now) {
        refill(now);
        if (tokens >= 1) {
            tokens -= 1;
            return 0;
        }
        return (long) Math.ceil((1 - tokens) / tokensPerNano);
    }

    private void refill(long now) {
        tokens = Math.min(capacity, tokens + (now - lastRefill) * tokensPerNano);
        lastRefill = now;
    }
}
