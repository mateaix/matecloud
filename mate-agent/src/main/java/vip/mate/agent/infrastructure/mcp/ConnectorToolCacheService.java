package vip.mate.agent.infrastructure.mcp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import vip.mate.agent.domain.adapter.port.ConnectorClusterSyncPort;
import vip.mate.agent.domain.adapter.port.ConnectorDistributedLockPort;
import vip.mate.agent.domain.adapter.port.ConnectorMcpClientPort;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Multi-tier distributed tool catalog cache (Caffeine L1 5m + Redis L2 30m)
 * protected by single-flight distributed locking to eliminate discovery thundering herds.
 */
@Slf4j
@Service
public class ConnectorToolCacheService {

    private static final String REDIS_KEY_PREFIX = "mate:agent:connector:tools:";
    private static final Duration L2_TTL = Duration.ofMinutes(30);
    private static final TypeReference<List<ConnectorToolDescriptor>> TOOL_LIST_TYPE = new TypeReference<>() {};

    private final ConnectorMcpClientPort mcpClientPort;
    private final ConnectorDistributedLockPort lockPort;
    private final ConnectorClusterSyncPort clusterSyncPort;
    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ObjectMapper objectMapper;

    private final Cache<String, List<ConnectorToolDescriptor>> l1Cache = Caffeine.newBuilder()
            .maximumSize(512)
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .build();

    public ConnectorToolCacheService(ConnectorMcpClientPort mcpClientPort,
                                     ConnectorDistributedLockPort lockPort,
                                     ConnectorClusterSyncPort clusterSyncPort,
                                     ObjectProvider<RedissonClient> redissonProvider,
                                     ObjectMapper objectMapper) {
        this.mcpClientPort = mcpClientPort;
        this.lockPort = lockPort;
        this.clusterSyncPort = clusterSyncPort;
        this.redissonProvider = redissonProvider;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void registerEvictionListener() {
        if (clusterSyncPort != null) {
            clusterSyncPort.registerListener(event -> {
                if ("EVICT".equals(event.action())) {
                    evictLocal(event.tenantId(), event.connectorId());
                    evictL2(event.tenantId(), event.connectorId());
                }
            });
        }
    }

    public List<ConnectorToolDescriptor> getTools(ConnectorSpec spec, boolean forceRefresh) {
        String key = spec.poolKey();
        if (!forceRefresh) {
            List<ConnectorToolDescriptor> l1 = l1Cache.getIfPresent(key);
            if (l1 != null) {
                return l1;
            }
            List<ConnectorToolDescriptor> l2 = readL2(key);
            if (l2 != null) {
                l1Cache.put(key, l2);
                return l2;
            }
        }

        String lockKey = "agent:connector:discover:" + spec.tenantId() + ":" + spec.connectorId();
        return lockPort.executeWithLock(lockKey, 15, () -> {
            if (!forceRefresh) {
                List<ConnectorToolDescriptor> l1Again = l1Cache.getIfPresent(key);
                if (l1Again != null) {
                    return l1Again;
                }
                List<ConnectorToolDescriptor> l2Again = readL2(key);
                if (l2Again != null) {
                    l1Cache.put(key, l2Again);
                    return l2Again;
                }
            }
            List<ConnectorToolDescriptor> fresh = mcpClientPort.listTools(spec);
            put(spec, fresh);
            return fresh;
        });
    }

    public List<ConnectorToolDescriptor> getCachedOnly(ConnectorSpec spec) {
        String key = spec.poolKey();
        List<ConnectorToolDescriptor> l1 = l1Cache.getIfPresent(key);
        if (l1 != null) {
            return l1;
        }
        List<ConnectorToolDescriptor> l2 = readL2(key);
        if (l2 != null) {
            l1Cache.put(key, l2);
            return l2;
        }
        return List.of();
    }

    public void put(ConnectorSpec spec, List<ConnectorToolDescriptor> tools) {
        List<ConnectorToolDescriptor> safe = tools == null ? List.of() : List.copyOf(tools);
        String key = spec.poolKey();
        l1Cache.put(key, safe);
        writeL2(key, safe);
    }

    public void evictLocal(String tenantId, String connectorId) {
        String prefix = (tenantId == null ? "0" : tenantId) + "::" + connectorId + "::";
        l1Cache.asMap().keySet().removeIf(k -> k.startsWith(prefix));
    }

    public void evictL2(String tenantId, String connectorId) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        String prefix = (tenantId == null ? "0" : tenantId) + "::" + connectorId + "::";
        try {
            redisson.getKeys().deleteByPattern(REDIS_KEY_PREFIX + prefix + "*");
        } catch (Exception e) {
            log.debug("[mate-agent-connector] L2 tool cache evict skipped for {}: {}", connectorId, e.getMessage());
        }
    }

    private List<ConnectorToolDescriptor> readL2(String key) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return null;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(REDIS_KEY_PREFIX + key);
            String json = bucket.get();
            if (json == null || json.isBlank()) {
                return null;
            }
            return objectMapper.readValue(json, TOOL_LIST_TYPE);
        } catch (Exception e) {
            log.debug("[mate-agent-connector] L2 tool cache read miss: {}", e.getMessage());
            return null;
        }
    }

    private void writeL2(String key, List<ConnectorToolDescriptor> tools) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            RBucket<String> bucket = redisson.getBucket(REDIS_KEY_PREFIX + key);
            bucket.set(objectMapper.writeValueAsString(tools), L2_TTL);
        } catch (Exception e) {
            log.debug("[mate-agent-connector] L2 tool cache write skipped: {}", e.getMessage());
        }
    }
}
