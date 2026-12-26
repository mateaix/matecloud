package vip.mate.agent.infrastructure.adapter.port;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-process SSE broadcaster keyed by {@code taskId}.
 *
 * <p>Phase 2+ can bridge across replicas via RabbitMQ/Redis pub-sub without
 * changing callers since they depend only on {@link AgentEventPublisherPort}.</p>
 */
@Slf4j
@Component
public class SseAgentEventPublisher implements AgentEventPublisherPort {

    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emitters =
            new ConcurrentHashMap<>();

    public SseEmitter subscribe(String taskId) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitters.computeIfAbsent(taskId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        Runnable cleanup = () -> remove(taskId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());
        try {
            emitter.send(SseEmitter.event().name("connected").data(taskId));
        } catch (IOException e) {
            cleanup.run();
        }
        return emitter;
    }

    @Override
    public void publish(AgentStreamEvent event) {
        List<SseEmitter> list = emitters.get(event.taskId());
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name(event.type()).data(event));
            } catch (Exception e) {
                log.debug("[mate-agent] removing dead SSE emitter for task {}", event.taskId());
                remove(event.taskId(), emitter);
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
}
