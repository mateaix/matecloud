package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.valobj.LlmChatMessage;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.model.valobj.LlmToolDefinition;

import java.util.List;

public interface AgentLlmPort {
    String generatePlan(AgentProfileAggregate profile, String goal);

    String summarizeEvidence(AgentProfileAggregate profile, String goal, String evidenceSummary);

    default String generatePlan(AgentProfileAggregate profile, String overrideModelCode,
                                String extraSystemContext, String goal) {
        return generatePlan(profile, goal);
    }

    default String summarizeEvidence(AgentProfileAggregate profile, String overrideModelCode,
                                     String extraSystemContext, String goal, String evidenceSummary) {
        return summarizeEvidence(profile, goal, evidenceSummary);
    }

    default LlmChatResult chat(AgentProfileAggregate profile, String overrideModelCode,
                               String extraSystemContext, List<LlmChatMessage> messages) {
        String lastUser = "";
        if (messages != null) {
            for (int i = messages.size() - 1; i >= 0; i--) {
                LlmChatMessage m = messages.get(i);
                if (m != null && "user".equalsIgnoreCase(m.role()) && m.content() != null) {
                    lastUser = m.content();
                    break;
                }
            }
        }
        String text = summarizeEvidence(profile, lastUser, "");
        return new LlmChatResult("builtin", overrideModelCode == null ? "" : overrideModelCode,
                text, "", 0L, 0L, 0L, 0L, false);
    }

    default LlmChatResult chatWithTools(AgentProfileAggregate profile, String overrideModelCode,
                                        String extraSystemContext, List<LlmChatMessage> messages,
                                        List<LlmToolDefinition> tools) {
        return chat(profile, overrideModelCode, extraSystemContext, messages);
    }
}
