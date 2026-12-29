package vip.mate.agent.infrastructure.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ConnectorHealthPort;
import vip.mate.agent.domain.model.valobj.ConnectorHealthEntry;
import vip.mate.agent.types.enums.ConnectorFailureKind;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Cluster-shared circuit breaker and latency telemetry registry for connectors.
 * Stores absolute {@code cooldownUntilEpochMs} in Redis and local Caffeine read-through
 * cache so remaining cooldown seconds are always computed accurately against the clock.
 */
@Slf4j
@Component
public class DistributedConnectorHealthAdapter implements ConnectorHealthPort {

    private static final long[] COOLDOWN_LADDER_SEC = {30L, 90L, 300L, 600L};
    private static final int LATENCY_WINDOW = 64;
    private static final String REDIS_MAP_PREFIX = "mate:agent:connector:health:";

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    private final Map<String, LocalState> localStates = new ConcurrentHashMap<>();
    private final Cache<String, HealthRecord> readCache = Caffeine.newBuilder()
            .expireAfterWrite(5, TimeUnit.SECONDS)
            .maximumSize(1024)
            .build();

    public record HealthRecord(
            String connectorId,
            String connectorName,
            String kind,
            String failureKind,
            int consecutiveFailures,
            String lastError,
            long cooldownUntilEpochMs,
            long totalCalls,
            long errorCalls,
            long p50LatencyMs,
            long p95LatencyMs,
            long lastSuccessEpochMs,
            long lastFailureEpochMs
    ) {
        public ConnectorHealthEntry toEntry(long nowMs) {
            long rem = Math.max(0L, (cooldownUntilEpochMs - nowMs + 999L) / 1000L);
            return new ConnectorHealthEntry(
                    connectorId,
                    connectorName,
                    kind,
                    rem > 0 ? "COOLDOWN" : "HEALTHY",
                    failureKind == null ? "" : failureKind,
                    consecutiveFailures,
                    lastError == null ? "" : lastError,
                    rem,
                    totalCalls,
                    errorCalls,
                    p50LatencyMs,
                    p95LatencyMs,
                    lastSuccessEpochMs,
                    lastFailureEpochMs
            );
        }
    }

    @Autowired
    public DistributedConnectorHealthAdapter(ObjectProvider<RedissonClient> redissonProvider,
                                             ObjectMapper objectMapper) {
        this(redissonProvider, objectMapper, Clock.systemUTC());
    }

    public DistributedConnectorHealthAdapter(ObjectProvider<RedissonClient> redissonProvider,
                                             ObjectMapper objectMapper,
                                             Clock clock) {
        this.redissonProvider = redissonProvider;
        this.objectMapper = objectMapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    private static final class LocalState {
        final String connectorId;
        String connectorName;
        String kind;
        ConnectorFailureKind failureKind;
        int consecutiveFailures;
        String lastError = "";
        long cooldownUntilEpochMs;
        long totalCalls;
        long errorCalls;
        long lastSuccessEpochMs;
        long lastFailureEpochMs;
        final long[] latencies = new long[LATENCY_WINDOW];
        int latCursor;
        int latCount;

        LocalState(String connectorId, String connectorName, String kind) {
            this.connectorId = connectorId;
            this.connectorName = connectorName == null ? connectorId : connectorName;
            this.kind = kind == null ? "" : kind;
        }

        synchronized void recordLatency(long latencyMs) {
            latencies[latCursor] = Math.max(0L, latencyMs);
            latCursor = (latCursor + 1) % LATENCY_WINDOW;
            if (latCount < LATENCY_WINDOW) {
                latCount++;
            }
        }

        synchronized long percentile(int p) {
            if (latCount == 0) {
                return 0L;
            }
            long[] copy = Arrays.copyOf(latencies, latCount);
            Arrays.sort(copy);
            int idx = (int) Math.ceil((p / 100.0) * copy.length) - 1;
            return copy[Math.max(0, Math.min(copy.length - 1, idx))];
        }
    }

    @Override
    public boolean isAvailable(String tenantId, String connectorId) {
        return cooldownRemainingSec(tenantId, connectorId) <= 0;
    }

    @Override
    public long cooldownRemainingSec(String tenantId, String connectorId) {
        long now = clock.millis();
        String key = stateKey(tenantId, connectorId);
        HealthRecord cached = readCache.getIfPresent(key);
        if (cached != null) {
            return remainingSec(cached.cooldownUntilEpochMs(), now);
        }
        HealthRecord remote = loadFromRedis(tenantId, connectorId);
        if (remote != null) {
            readCache.put(key, remote);
            return remainingSec(remote.cooldownUntilEpochMs(), now);
        }
        LocalState st = localStates.get(key);
        if (st == null) {
            return 0L;
        }
        synchronized (st) {
            return remainingSec(st.cooldownUntilEpochMs, now);
        }
    }

    @Override
    public void recordSuccess(String tenantId, String connectorId, String connectorName, String kind, long latencyMs) {
        long now = clock.millis();
        String key = stateKey(tenantId, connectorId);
        LocalState st = localStates.computeIfAbsent(key, k -> new LocalState(connectorId, connectorName, kind));
        HealthRecord rec;
        synchronized (st) {
            st.connectorName = nonBlank(connectorName, st.connectorName);
            st.kind = nonBlank(kind, st.kind);
            st.totalCalls++;
            st.consecutiveFailures = 0;
            st.cooldownUntilEpochMs = 0L;
            st.failureKind = null;
            st.lastError = "";
            st.lastSuccessEpochMs = now;
            st.recordLatency(latencyMs);
            rec = toRecord(st);
        }
        readCache.put(key, rec);
        saveToRedis(tenantId, connectorId, rec);
    }

    @Override
    public ConnectorFailureKind recordFailure(String tenantId, String connectorId, String connectorName, String kind,
                                              int httpStatus, String errorMessage, long latencyMs) {
        ConnectorFailureKind fk = classify(httpStatus, errorMessage);
        long now = clock.millis();
        String key = stateKey(tenantId, connectorId);
        LocalState st = localStates.computeIfAbsent(key, k -> new LocalState(connectorId, connectorName, kind));
        HealthRecord rec;
        synchronized (st) {
            st.connectorName = nonBlank(connectorName, st.connectorName);
            st.kind = nonBlank(kind, st.kind);
            st.totalCalls++;
            st.errorCalls++;
            st.recordLatency(latencyMs);
            st.lastFailureEpochMs = now;
            st.lastError = truncate(errorMessage, 280);
            if (fk != ConnectorFailureKind.BAD_REQUEST) {
                st.failureKind = fk;
                st.consecutiveFailures++;
                int idx = Math.min(st.consecutiveFailures - 1, COOLDOWN_LADDER_SEC.length - 1);
                st.cooldownUntilEpochMs = now + COOLDOWN_LADDER_SEC[idx] * 1000L;
            }
            rec = toRecord(st);
        }
        readCache.put(key, rec);
        saveToRedis(tenantId, connectorId, rec);
        return fk;
    }

    @Override
    public List<ConnectorHealthEntry> snapshot(String tenantId) {
        long now = clock.millis();
        String resolvedTenant = normalizeTenant(tenantId);
        Map<String, ConnectorHealthEntry> merged = new LinkedHashMap<>();

        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                RMap<String, String> map = redisson.getMap(REDIS_MAP_PREFIX + resolvedTenant);
                for (Map.Entry<String, String> e : map.readAllMap().entrySet()) {
                    try {
                        HealthRecord rec = objectMapper.readValue(e.getValue(), HealthRecord.class);
                        merged.put(e.getKey(), rec.toEntry(now));
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception e) {
                log.debug("[mate-agent-connector] health redis read fallback: {}", e.getMessage());
            }
        }

        String prefix = resolvedTenant + "::";
        for (Map.Entry<String, LocalState> e : localStates.entrySet()) {
            if (e.getKey().startsWith(prefix)) {
                synchronized (e.getValue()) {
                    merged.putIfAbsent(e.getValue().connectorId, toRecord(e.getValue()).toEntry(now));
                }
            }
        }
        List<ConnectorHealthEntry> out = new ArrayList<>(merged.values());
        out.sort(Comparator.comparingLong(ConnectorHealthEntry::cooldownRemainingSec).reversed()
                .thenComparing(ConnectorHealthEntry::connectorName));
        return out;
    }

    @Override
    public void reset(String tenantId, String connectorId) {
        String key = stateKey(tenantId, connectorId);
        localStates.remove(key);
        readCache.invalidate(key);
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                redisson.getMap(REDIS_MAP_PREFIX + normalizeTenant(tenantId)).remove(connectorId);
            } catch (Exception e) {
                log.debug("[mate-agent-connector] health redis reset failed: {}", e.getMessage());
            }
        }
    }

    @Override
    public void resetAll(String tenantId) {
        String resolvedTenant = normalizeTenant(tenantId);
        String prefix = resolvedTenant + "::";
        localStates.keySet().removeIf(k -> k.startsWith(prefix));
        readCache.asMap().keySet().removeIf(k -> k.startsWith(prefix));
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                redisson.getMap(REDIS_MAP_PREFIX + resolvedTenant).delete();
            } catch (Exception e) {
                log.debug("[mate-agent-connector] health redis resetAll failed: {}", e.getMessage());
            }
        }
    }

    public ConnectorFailureKind classify(int httpStatus, String errorMessage) {
        String msg = errorMessage == null ? "" : errorMessage.toLowerCase(Locale.ROOT);
        if (httpStatus == 401 || httpStatus == 403
                || msg.contains("unauthorized") || msg.contains("forbidden") || msg.contains("invalid token")) {
            return ConnectorFailureKind.AUTH;
        }
        if (httpStatus == 429 || msg.contains("rate limit") || msg.contains("too many requests")) {
            return ConnectorFailureKind.RATE_LIMIT;
        }
        if (httpStatus == 408 || httpStatus == 504 || msg.contains("timeout") || msg.contains("timed out")) {
            return ConnectorFailureKind.TIMEOUT;
        }
        if (httpStatus == 500 || httpStatus == 502 || httpStatus == 503
                || msg.contains("connection refused") || msg.contains("connectexception") || msg.contains("unavailable")) {
            return ConnectorFailureKind.UNAVAILABLE;
        }
        if (httpStatus == 400 || httpStatus == 422 || msg.contains("invalid argument")) {
            return ConnectorFailureKind.BAD_REQUEST;
        }
        return ConnectorFailureKind.UNKNOWN;
    }

    private HealthRecord loadFromRedis(String tenantId, String connectorId) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            RMap<String, String> map = redisson.getMap(REDIS_MAP_PREFIX + normalizeTenant(tenantId));
            String json = map.get(connectorId);
            if (json == null || json.isBlank()) {
                return null;
            }
            return objectMapper.readValue(json, HealthRecord.class);
        } catch (Exception e) {
            return null;
        }
    }

    private void saveToRedis(String tenantId, String connectorId, HealthRecord rec) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            RMap<String, String> map = redisson.getMap(REDIS_MAP_PREFIX + normalizeTenant(tenantId));
            map.put(connectorId, objectMapper.writeValueAsString(rec));
        } catch (Exception e) {
            log.debug("[mate-agent-connector] health redis write failed: {}", e.getMessage());
        }
    }

    private HealthRecord toRecord(LocalState st) {
        return new HealthRecord(
                st.connectorId,
                st.connectorName,
                st.kind,
                st.failureKind == null ? "" : st.failureKind.name(),
                st.consecutiveFailures,
                st.lastError,
                st.cooldownUntilEpochMs,
                st.totalCalls,
                st.errorCalls,
                st.percentile(50),
                st.percentile(95),
                st.lastSuccessEpochMs,
                st.lastFailureEpochMs
        );
    }

    private long remainingSec(long untilMs, long nowMs) {
        return Math.max(0L, (untilMs - nowMs + 999L) / 1000L);
    }

    private String stateKey(String tenantId, String connectorId) {
        return normalizeTenant(tenantId) + "::" + connectorId;
    }

    private String normalizeTenant(String tenantId) {
        return (tenantId == null || tenantId.isBlank()) ? "0" : tenantId;
    }

    private String nonBlank(String candidate, String fallback) {
        return (candidate == null || candidate.isBlank()) ? fallback : candidate;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
