package vip.mate.agent.domain.model.valobj;

import java.time.Instant;
import java.util.Map;

public record AgentStreamEvent(
        String taskId,
        String type,
        String speakerAgentId,
        String speakerName,
        Map<String, Object> payload,
        long timestampMs,
        long seq
) {
    public AgentStreamEvent(String taskId, String type, String speakerAgentId,
                            String speakerName, Map<String, Object> payload, long timestampMs) {
        this(taskId, type, speakerAgentId, speakerName, payload, timestampMs, 0L);
    }

    public static AgentStreamEvent of(String taskId, String type, String speakerAgentId,
                                      String speakerName, Map<String, Object> payload) {
        return new AgentStreamEvent(taskId, type, speakerAgentId, speakerName, payload,
                Instant.now().toEpochMilli(), 0L);
    }

    public AgentStreamEvent withSeq(long nextSeq) {
        return new AgentStreamEvent(taskId, type, speakerAgentId, speakerName, payload, timestampMs, nextSeq);
    }
}
