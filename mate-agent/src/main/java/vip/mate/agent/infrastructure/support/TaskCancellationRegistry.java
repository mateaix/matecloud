package vip.mate.agent.infrastructure.support;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cluster-aware cooperative cancellation registry for active streaming LLM turns.
 * Uses local AtomicBoolean flags for zero-overhead polling inside SSE readers and
 * bridges cancellations across pods via Redisson Pub/Sub.
 */
@Slf4j
@Component
public class TaskCancellationRegistry {

    private static final String TOPIC_NAME = "mate:agent:stream:cancel";

    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ConcurrentHashMap<String, AtomicBoolean> flags = new ConcurrentHashMap<>();

    @Autowired
    public TaskCancellationRegistry(ObjectProvider<RedissonClient> redissonProvider) {
        this.redissonProvider = redissonProvider;
    }

    public TaskCancellationRegistry() {
        this(null);
    }

    @PostConstruct
    public void subscribeClusterCancel() {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            RTopic topic = redisson.getTopic(TOPIC_NAME);
            topic.addListener(String.class, (channel, taskId) -> {
                if (taskId != null && !taskId.isBlank()) {
                    AtomicBoolean flag = flags.get(taskId);
                    if (flag != null) {
                        flag.set(true);
                    }
                }
            });
            log.info("[mate-agent-stream] cluster cancel topic subscribed on {}", TOPIC_NAME);
        } catch (Exception e) {
            log.debug("[mate-agent-stream] cluster cancel subscribe skipped: {}", e.getMessage());
        }
    }

    public AtomicBoolean register(String taskId) {
        AtomicBoolean flag = new AtomicBoolean(false);
        flags.put(taskId, flag);
        return flag;
    }

    public void cancel(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return;
        }
        AtomicBoolean flag = flags.computeIfAbsent(taskId, k -> new AtomicBoolean(false));
        flag.set(true);
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                redisson.getTopic(TOPIC_NAME).publish(taskId);
            } catch (Exception e) {
                log.debug("[mate-agent-stream] cluster cancel publish skipped: {}", e.getMessage());
            }
        }
    }

    public boolean isCancelled(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            return false;
        }
        AtomicBoolean flag = flags.get(taskId);
        return flag != null && flag.get();
    }

    public void clear(String taskId) {
        if (taskId != null) {
            flags.remove(taskId);
        }
    }
}
