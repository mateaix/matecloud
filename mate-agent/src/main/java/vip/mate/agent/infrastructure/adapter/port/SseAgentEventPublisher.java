package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RList;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Distributed SSE broadcaster keyed by {@code taskId} with monotonic sequence IDs,
 * short-term replay buffer (Redis L2 + Caffeine L1), Redisson Pub/Sub cross-replica
 * fan-out, and periodic comment heartbeats.
 */
@Slf4j
@Component
public class SseAgentEventPublisher implements AgentEventPublisherPort {

    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;
    private static final int REPLAY_MAX_EVENTS = 200;
    private static final Duration REPLAY_TTL = Duration.ofMinutes(10);
    private static final String TOPIC_EVENTS = "mate:agent:stream:events";
    private static final String BUF_PREFIX = "mate:agent:stream:buf:";
    private static final String SEQ_PREFIX = "mate:agent:stream:seq:";

    private final String instanceId = UUID.randomUUID().toString();
    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ObjectMapper objectMapper;

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emitters =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> localSeqs = new ConcurrentHashMap<>();
    private final Cache<String, Deque<AgentStreamEvent>> localBuffer = Caffeine.newBuilder()
            .maximumSize(512)
            .expireAfterAccess(10, TimeUnit.MINUTES)
            .build();
    private final ScheduledExecutorService heartbeatExecutor;

    public record ClusterEnvelope(String instanceId, AgentStreamEvent event) {}

    @Autowired
    public SseAgentEventPublisher(ObjectProvider<RedissonClient> redissonProvider, ObjectMapper objectMapper) {
        this.redissonProvider = redissonProvider;
        this.objectMapper = objectMapper;
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "mate-agent-sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(this::sendHeartbeats, 20, 20, TimeUnit.SECONDS);
    }

    /** Convenience constructor for unit tests without Spring/Redis. */
    public SseAgentEventPublisher() {
        this(null, new ObjectMapper());
    }

    @PostConstruct
    public void subscribeClusterEvents() {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            RTopic topic = redisson.getTopic(TOPIC_EVENTS);
            topic.addListener(String.class, (channel, json) -> {
                if (json == null || json.isBlank()) {
                    return;
                }
                try {
                    ClusterEnvelope env = objectMapper.readValue(json, ClusterEnvelope.class);
                    if (env == null || env.event() == null || instanceId.equals(env.instanceId())) {
                        return;
                    }
                    deliverLocal(env.event());
                } catch (Exception e) {
                    log.debug("[mate-agent-sse] ignored malformed cluster event: {}", e.getMessage());
                }
            });
            log.info("[mate-agent-sse] cluster event fan-out subscribed on {} (instance {})", TOPIC_EVENTS, instanceId);
        } catch (Exception e) {
            log.debug("[mate-agent-sse] cluster event subscribe skipped: {}", e.getMessage());
        }
    }

    public SseEmitter subscribe(String taskId) {
        return subscribe(taskId, 0L);
    }

    public SseEmitter subscribe(String taskId, long afterSeq) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitters.computeIfAbsent(taskId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable cleanup = () -> remove(taskId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data(taskId));
            if (afterSeq >= 0) {
                for (AgentStreamEvent ev : replayAfter(taskId, afterSeq)) {
                    emitter.send(SseEmitter.event()
                            .id(String.valueOf(ev.seq()))
                            .name(ev.type())
                            .data(ev));
                }
            }
        } catch (IOException e) {
            cleanup.run();
        }
        return emitter;
    }

    @Override
    public void publish(AgentStreamEvent rawEvent) {
        if (rawEvent == null || rawEvent.taskId() == null) {
            return;
        }
        long seq = rawEvent.seq() > 0 ? rawEvent.seq() : nextSeq(rawEvent.taskId());
        AgentStreamEvent event = rawEvent.withSeq(seq);
        appendLocalBuffer(event);
        appendRedisBufferAndBroadcast(event);
        deliverLocal(event);
    }

    public List<AgentStreamEvent> replayAfter(String taskId, long afterSeq) {
        if (taskId == null || taskId.isBlank()) {
            return List.of();
        }
        List<AgentStreamEvent> fromRedis = readRedisBuffer(taskId);
        if (!fromRedis.isEmpty()) {
            return fromRedis.stream().filter(ev -> ev.seq() > afterSeq).toList();
        }
        Deque<AgentStreamEvent> deque = localBuffer.getIfPresent(taskId);
        if (deque == null) {
            return List.of();
        }
        synchronized (deque) {
            List<AgentStreamEvent> out = new ArrayList<>();
            for (AgentStreamEvent ev : deque) {
                if (ev.seq() > afterSeq) {
                    out.add(ev);
                }
            }
            return out;
        }
    }

    private long nextSeq(String taskId) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                RAtomicLong counter = redisson.getAtomicLong(SEQ_PREFIX + taskId);
                long v = counter.incrementAndGet();
                if (v == 1L) {
                    counter.expire(REPLAY_TTL);
                }
                return v;
            } catch (Exception e) {
                log.debug("[mate-agent-sse] Redis seq fallback: {}", e.getMessage());
            }
        }
        return localSeqs.computeIfAbsent(taskId, k -> new AtomicLong(0)).incrementAndGet();
    }

    private void appendLocalBuffer(AgentStreamEvent event) {
        Deque<AgentStreamEvent> deque = localBuffer.get(event.taskId(), k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(event);
            while (deque.size() > REPLAY_MAX_EVENTS) {
                deque.removeFirst();
            }
        }
    }

    private void appendRedisBufferAndBroadcast(AgentStreamEvent event) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return;
        }
        try {
            String eventJson = objectMapper.writeValueAsString(event);
            RList<String> list = redisson.getList(BUF_PREFIX + event.taskId());
            list.add(eventJson);
            if (list.size() > REPLAY_MAX_EVENTS) {
                list.trim(list.size() - REPLAY_MAX_EVENTS, list.size() - 1);
            }
            list.expire(REPLAY_TTL);
            redisson.getTopic(TOPIC_EVENTS).publish(objectMapper.writeValueAsString(new ClusterEnvelope(instanceId, event)));
        } catch (Exception e) {
            log.debug("[mate-agent-sse] Redis publish/buffer skipped: {}", e.getMessage());
        }
    }

    private List<AgentStreamEvent> readRedisBuffer(String taskId) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson == null) {
            return List.of();
        }
        try {
            RList<String> list = redisson.getList(BUF_PREFIX + taskId);
            List<String> items = list.readAll();
            if (items == null || items.isEmpty()) {
                return List.of();
            }
            List<AgentStreamEvent> out = new ArrayList<>(items.size());
            for (String json : items) {
                out.add(objectMapper.readValue(json, AgentStreamEvent.class));
            }
            return out;
        } catch (Exception e) {
            log.debug("[mate-agent-sse] Redis replay read fallback: {}", e.getMessage());
            return List.of();
        }
    }

    private void deliverLocal(AgentStreamEvent event) {
        List<SseEmitter> list = emitters.get(event.taskId());
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event()
                        .id(String.valueOf(event.seq()))
                        .name(event.type())
                        .data(event));
            } catch (Exception e) {
                log.debug("[mate-agent] removing dead SSE emitter for task {}", event.taskId());
                remove(event.taskId(), emitter);
            }
        }
    }

    private void sendHeartbeats() {
        for (var entry : emitters.entrySet()) {
            String taskId = entry.getKey();
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (Exception e) {
                    remove(taskId, emitter);
                }
            }
        }
    }

    private void remove(String taskId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.get(taskId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emitters.remove(taskId);
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        heartbeatExecutor.shutdownNow();
        for (var entry : emitters.entrySet()) {
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                }
            }
        }
        emitters.clear();
    }
}
