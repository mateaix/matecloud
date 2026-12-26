package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;

public interface AgentLlmPort {
    String generatePlan(AgentProfileAggregate profile, String goal);
    String summarizeEvidence(AgentProfileAggregate profile, String goal, String evidenceSummary);
}
