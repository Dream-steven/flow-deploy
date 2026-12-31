package com.demo.cicd.core.gate;

import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/**
 * 全局并发计数闸门（Redis）。
 */
@Component
public class ConcurrencyGate {

    private static final String KEY = "cicd:gate:global-concurrent";

    private final RedissonClient redisson;

    public ConcurrencyGate(RedissonClient redisson) {
        this.redisson = redisson;
    }

    public boolean tryAcquire(int max) {
        RAtomicLong counter = redisson.getAtomicLong(KEY);
        long v = counter.incrementAndGet();
        if (v > max) {
            counter.decrementAndGet();
            return false;
        }
        return true;
    }

    public void release() {
        RAtomicLong counter = redisson.getAtomicLong(KEY);
        if (counter.get() > 0) {
            counter.decrementAndGet();
        }
    }
}
