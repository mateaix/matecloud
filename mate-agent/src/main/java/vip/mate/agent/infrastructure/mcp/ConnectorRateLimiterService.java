package vip.mate.agent.infrastructure.mcp;

import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Distributed per-connector QPS rate limiter backed by Redisson {@link RRateLimiter},
 * with a lightweight lock-free local fixed-window fallback when Redis is absent.
 */
@Slf4j
@Service
public class ConnectorRateLimiterService {

    private static final String PREFIX = "mate:agent:connector:rl:";

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ConcurrentHashMap<String, LocalWindow> localWindows = new ConcurrentHashMap<>();

    private static final class LocalWindow {
        final AtomicLong windowSec = new AtomicLong(System.currentTimeMillis() / 1000L);
        final AtomicInteger counter = new AtomicInteger(0);
    }

    public ConnectorRateLimiterService(ObjectProvider<RedissonClient> redissonProvider) {
        this.redissonProvider = redissonProvider;
    }

    public boolean tryAcquire(String tenantId, String connectorId, int qpsLimit) {
        int safeQps = Math.max(1, Math.min(500, qpsLimit <= 0 ? 20 : qpsLimit));
        String key = PREFIX + (tenantId == null ? "0" : tenantId) + ":" + connectorId;
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                RRateLimiter limiter = redisson.getRateLimiter(key);
                limiter.trySetRate(RateType.OVERALL, safeQps, Duration.ofSeconds(1));
                return limiter.tryAcquire(1);
            } catch (Exception e) {
                log.debug("[mate-agent-connector] rate limiter fallback for {}: {}", connectorId, e.getMessage());
            }
        }
        return tryAcquireLocal(key, safeQps);
    }

    private boolean tryAcquireLocal(String key, int qps) {
        long nowSec = System.currentTimeMillis() / 1000L;
        LocalWindow w = localWindows.computeIfAbsent(key, k -> new LocalWindow());
        long prev = w.windowSec.get();
        if (prev != nowSec && w.windowSec.compareAndSet(prev, nowSec)) {
            w.counter.set(0);
        }
        return w.counter.incrementAndGet() <= qps;
    }
}
