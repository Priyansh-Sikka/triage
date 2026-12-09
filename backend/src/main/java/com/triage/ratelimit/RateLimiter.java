package com.erdem.triage.ratelimit;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Fixed-window per-tenant rate limiter backed by Redis. A single atomic INCR
 * per request keeps it cheap and correct across instances.
 */
@Component
public class RateLimiter {

    private final StringRedisTemplate redis;
    private final int requestsPerMinute;

    public RateLimiter(
            StringRedisTemplate redis,
            @Value("${triage.rate-limit.requests-per-minute}") int requestsPerMinute) {
        this.redis = redis;
        this.requestsPerMinute = requestsPerMinute;
    }

    /** @return true if the request is within the tenant's per-minute budget. */
    public boolean tryAcquire(String tenantId) {
        long window = System.currentTimeMillis() / 60_000;
        String key = "ratelimit:" + tenantId + ":" + window;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofMinutes(1));
        }
        return count != null && count <= requestsPerMinute;
    }
}
