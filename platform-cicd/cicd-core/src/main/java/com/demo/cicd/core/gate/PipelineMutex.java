package com.demo.cicd.core.gate;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 同流水线互斥锁（Redisson RLock，租期 5 分钟）。
 */
@Component
public class PipelineMutex {

    private static final long LEASE_SECONDS = 300;

    private final RedissonClient redisson;

    public PipelineMutex(RedissonClient redisson) {
        this.redisson = redisson;
    }

    public RLock lock(Long pipelineId) {
        return redisson.getLock("cicd:mutex:pipeline:" + pipelineId);
    }

    public boolean tryLock(RLock lock) {
        try {
            return lock.tryLock(0, LEASE_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public void unlock(RLock lock) {
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
