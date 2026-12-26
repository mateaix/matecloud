package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.AgentStreamEvent;

public interface AgentEventPublisherPort {
    void publish(AgentStreamEvent event);
}
