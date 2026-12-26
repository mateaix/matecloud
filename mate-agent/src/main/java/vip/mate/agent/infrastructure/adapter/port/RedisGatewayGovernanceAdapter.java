package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.GatewayGovernancePort;
import vip.mate.agent.domain.model.valobj.GatewayGrayRuleSpec;
import vip.mate.agent.domain.model.valobj.GatewayRateLimitRuleSpec;
import vip.mate.agent.domain.model.valobj.GatewayTimeoutRuleSpec;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Live gateway governance adapter speaking the exact same Redis hash & topic
 * protocol as {@code mate-gateway}'s {@code GovernanceRuleStore}.
 *
 * <p>Falls back cleanly to an in-memory map when Redisson is unavailable
 * (e.g. unit tests or offline dev mode).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisGatewayGovernanceAdapter implements GatewayGovernancePort {

    public static final String MAP_GRAY = "mate:gateway:gray";
    public static final String MAP_RATELIMIT = "mate:gateway:ratelimit";
    public static final String MAP_TIMEOUT = "mate:gateway:timeout";
    public static final String TOPIC_CHANGED = "mate:gateway:rules:changed";

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ObjectMapper objectMapper;

    private final Map<String, GatewayGrayRuleSpec> localGray = new ConcurrentHashMap<>();
    private final Map<String, GatewayRateLimitRuleSpec> localRateLimit = new ConcurrentHashMap<>();
    private final Map<String, GatewayTimeoutRuleSpec> localTimeout = new ConcurrentHashMap<>();

    @Override
    public GatewayGrayRuleSpec getGray(String service) {
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client != null) {
            try {
                String json = client.<String, String>getMap(MAP_GRAY).get(service);
                if (json != null && !json.isBlank()) {
                    return objectMapper.readValue(json, GatewayGrayRuleSpec.class);
                }
            } catch (Exception e) {
                log.debug("[mate-agent] redis getGray fallback for {}: {}", service, e.getMessage());
            }
        }
        return localGray.getOrDefault(service, GatewayGrayRuleSpec.off(service));
    }

    @Override
    public void saveGray(GatewayGrayRuleSpec rule) {
        localGray.put(rule.service(), rule);
        writeRedis(MAP_GRAY, rule.service(), rule, "gray");
    }

    @Override
    public GatewayRateLimitRuleSpec getRateLimit(String service) {
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client != null) {
            try {
                String json = client.<String, String>getMap(MAP_RATELIMIT).get(service);
                if (json != null && !json.isBlank()) {
                    return objectMapper.readValue(json, GatewayRateLimitRuleSpec.class);
                }
            } catch (Exception e) {
                log.debug("[mate-agent] redis getRateLimit fallback for {}: {}", service, e.getMessage());
            }
        }
        return localRateLimit.getOrDefault(service, GatewayRateLimitRuleSpec.off(service));
    }

    @Override
    public void saveRateLimit(GatewayRateLimitRuleSpec rule) {
        localRateLimit.put(rule.service(), rule);
        writeRedis(MAP_RATELIMIT, rule.service(), rule, "ratelimit");
    }

    @Override
    public GatewayTimeoutRuleSpec getTimeout(String service) {
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client != null) {
            try {
                String json = client.<String, String>getMap(MAP_TIMEOUT).get(service);
                if (json != null && !json.isBlank()) {
                    return objectMapper.readValue(json, GatewayTimeoutRuleSpec.class);
                }
            } catch (Exception e) {
                log.debug("[mate-agent] redis getTimeout fallback for {}: {}", service, e.getMessage());
            }
        }
        return localTimeout.getOrDefault(service, GatewayTimeoutRuleSpec.off(service));
    }

    @Override
    public void saveTimeout(GatewayTimeoutRuleSpec rule) {
        localTimeout.put(rule.service(), rule);
        writeRedis(MAP_TIMEOUT, rule.service(), rule, "timeout");
    }

    private void writeRedis(String mapName, String service, Object rule, String eventType) {
        RedissonClient client = redissonProvider.getIfAvailable();
        if (client == null) {
            log.info("[mate-agent] Redisson unavailable — stored {} rule for {} in local memory", eventType, service);
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(rule);
            client.<String, String>getMap(mapName).put(service, json);
            client.getTopic(TOPIC_CHANGED).publish(eventType);
            log.info("[mate-agent] published gateway {} rule update for {}", eventType, service);
        } catch (Exception e) {
            log.warn("[mate-agent] failed writing gateway rule {}/{} to Redis (local snapshot updated): {}",
                    mapName, service, e.getMessage());
        }
    }
}
