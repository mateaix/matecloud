package vip.mate.agent.domain.model.valobj;

import java.time.Instant;
import java.util.Map;

public record AgentStreamEvent(
        String taskId,
        String type,
        String speakerAgentId,
        String speakerName,
        Map<String, Object> payload,
        long timestampMs
) {
    public static AgentStreamEvent of(String taskId, String type, String speakerAgentId,
                                      String speakerName, Map<String, Object> payload) {
        return new AgentStreamEvent(taskId, type, speakerAgentId, speakerName, payload,
                Instant.now().toEpochMilli());
    }
}
