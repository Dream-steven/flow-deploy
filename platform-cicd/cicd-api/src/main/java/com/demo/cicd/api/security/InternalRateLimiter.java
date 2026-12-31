package com.demo.cicd.api.security;

import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 内部接口令牌桶限流（按 workerId 维度，固定窗口近似实现）。
 * 超限返回 false，调用方返回 429 并带 Retry-After。
 */
@Component
public class InternalRateLimiter {

    private final RedissonClient redisson;
    private final int rate;
    private final int capacity;

    public InternalRateLimiter(RedissonClient redisson,
                               @Value("${cicd.service.ratelimit.rate:200}") int rate,
                               @Value("${cicd.service.ratelimit.capacity:400}") int capacity) {
        this.redisson = redisson;
        this.rate = rate;
        this.capacity = capacity;
    }

    public boolean tryAcquire(String workerId) {
        try {
            long second = System.currentTimeMillis() / 1000;
            String key = "svc:ratelimit:" + workerId + ":" + second;
            RAtomicLong counter = redisson.getAtomicLong(key);
            long v = counter.incrementAndGet();
            if (v == 1) {
                counter.expire(Duration.ofSeconds(2));
            }
            return v <= Math.max(rate, capacity);
        } catch (Exception e) {
            // Redis 抖动时放行，避免把 Worker 误判为超限
            return true;
        }
    }
}
