package vip.mate.agent.infrastructure.adapter.port;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ConnectorDistributedLockPort;
import vip.mate.starter.lock.DistributedLockException;
import vip.mate.starter.lock.DistributedLockService;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Single-flight distributed lock backed by Redisson {@link DistributedLockService},
 * falling back to per-key {@link ReentrantLock} when running without Redis.
 */
@Slf4j
@Component
public class RedissonConnectorLockAdapter implements ConnectorDistributedLockPort {

    private final ObjectProvider<DistributedLockService> lockServiceProvider;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    public RedissonConnectorLockAdapter(ObjectProvider<DistributedLockService> lockServiceProvider) {
        this.lockServiceProvider = lockServiceProvider;
    }

    @Override
    public <T> T executeWithLock(String lockKey, long waitSeconds, Supplier<T> action) {
        long safeWait = Math.max(1L, waitSeconds);
        DistributedLockService distributed = lockServiceProvider.getIfAvailable();
        if (distributed != null) {
            try {
                return distributed.executeWithLock(lockKey, safeWait, -1, TimeUnit.SECONDS, action);
            } catch (DistributedLockException e) {
                throw e;
            } catch (RuntimeException e) {
                log.debug("[mate-agent-connector] distributed lock fallback for {}: {}", lockKey, e.getMessage());
                if (e.getCause() instanceof IllegalStateException) {
                    return executeLocally(lockKey, safeWait, action);
                }
                throw e;
            }
        }
        return executeLocally(lockKey, safeWait, action);
    }

    private <T> T executeLocally(String lockKey, long waitSeconds, Supplier<T> action) {
        ReentrantLock lock = localLocks.computeIfAbsent(lockKey, k -> new ReentrantLock());
        boolean acquired = false;
        try {
            acquired = lock.tryLock(waitSeconds, TimeUnit.SECONDS);
            if (!acquired) {
                throw new IllegalStateException("Timeout acquiring local single-flight lock: " + lockKey);
            }
            return action.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted acquiring local lock: " + lockKey, e);
        } finally {
            if (acquired) {
                lock.unlock();
            }
        }
    }
}
