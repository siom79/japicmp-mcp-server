package com.github.siom79.japicmp.mcp.web;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class TokenBucketTest {

    private static final long START = 1_000L;

    @Test
    void allowsBurstUpToTheLimitAndThenTellsWhenTheNextRequestIsAllowed() {
        TokenBucket bucket = new TokenBucket(2, START);

        assertThat(bucket.acquire(START)).isZero();
        assertThat(bucket.acquire(START)).isZero();
        assertThat(bucket.acquire(START)).isEqualTo(TimeUnit.SECONDS.toNanos(30));
    }

    @Test
    void refillsAtTheConfiguredRate() {
        TokenBucket bucket = new TokenBucket(2, START);
        bucket.acquire(START);
        bucket.acquire(START);

        assertThat(bucket.acquire(START + TimeUnit.SECONDS.toNanos(30))).isZero();
        assertThat(bucket.acquire(START + TimeUnit.SECONDS.toNanos(30))).isPositive();
    }

    @Test
    void doesNotAccumulateMoreThanTheLimit() {
        TokenBucket bucket = new TokenBucket(2, START);
        long anHourLater = START + TimeUnit.HOURS.toNanos(1);

        assertThat(bucket.acquire(anHourLater)).isZero();
        assertThat(bucket.acquire(anHourLater)).isZero();
        assertThat(bucket.acquire(anHourLater)).isPositive();
    }
}
