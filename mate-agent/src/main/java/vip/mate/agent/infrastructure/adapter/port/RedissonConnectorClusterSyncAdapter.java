package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ConnectorClusterSyncPort;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Redisson Pub/Sub broadcaster keeping live MCP client pools and L1 tool caches
 * coherent across all pods. Gracefully degrades to local dispatch when Redis is absent.
 */
@Slf4j
@Component
public class RedissonConnectorClusterSyncAdapter implements ConnectorClusterSyncPort {

    public static final String TOPIC_NAME = "mate:agent:connector:events";

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ObjectMapper objectMapper;
    private final String instanceId = UUID.randomUUID().toString();
    private final List<Consumer<ClusterSyncEvent>> listeners = new CopyOnWriteArrayList<>();

    public RedissonConnectorClusterSyncAdapter(ObjectProvider<RedissonClient> redissonProvider,
                                               ObjectMapper objectMapper) {
        this.redissonProvider = redissonProvider;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void subscribe() {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            log.info("[mate-agent-connector] Redisson unavailable; cluster sync running in local-only mode");
            return;
        }
        try {
            RTopic topic = redisson.getTopic(TOPIC_NAME);
            topic.addListener(String.class, (channel, json) -> {
                try {
                    ClusterSyncEvent event = objectMapper.readValue(json, ClusterSyncEvent.class);
                    if (event == null || instanceId.equals(event.originInstanceId())) {
                        return;
                    }
                    notifyLocalListeners(event);
                } catch (Exception e) {
                    log.debug("[mate-agent-connector] ignored malformed cluster sync event: {}", e.getMessage());
                }
            });
            log.info("[mate-agent-connector] cluster sync subscribed on {} (instance {})", TOPIC_NAME, instanceId);
        } catch (Exception e) {
            log.warn("[mate-agent-connector] failed to subscribe cluster sync topic: {}", e.getMessage());
        }
    }

    @Override
    public void broadcastEvict(String tenantId, String connectorId, String reason) {
        ClusterSyncEvent event = new ClusterSyncEvent(instanceId, tenantId, connectorId, "EVICT", reason);
        notifyLocalListeners(event);
        publishRemote(event);
    }

    @Override
    public void broadcastHealthEvent(String tenantId, String connectorId, String action) {
        ClusterSyncEvent event = new ClusterSyncEvent(instanceId, tenantId, connectorId, action, "");
        notifyLocalListeners(event);
        publishRemote(event);
    }

    @Override
    public void registerListener(Consumer<ClusterSyncEvent> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    private void notifyLocalListeners(ClusterSyncEvent event) {
        for (Consumer<ClusterSyncEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception e) {
                log.warn("[mate-agent-connector] cluster sync listener failed for {}: {}", event.action(), e.getMessage());
            }
        }
    }

    private void publishRemote(ClusterSyncEvent event) {
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(event);
            redisson.getTopic(TOPIC_NAME).publish(json);
        } catch (Exception e) {
            log.warn("[mate-agent-connector] failed to publish cluster event {}: {}", event.action(), e.getMessage());
        }
    }
}
