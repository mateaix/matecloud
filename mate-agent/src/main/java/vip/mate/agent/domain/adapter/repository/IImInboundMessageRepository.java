package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ImInboundMessageAggregate;
import vip.mate.agent.types.enums.ImInboundChannel;

import java.util.List;
import java.util.Optional;

public interface IImInboundMessageRepository {
    Optional<ImInboundMessageAggregate> findByChannelAndExternalId(ImInboundChannel channel, String externalMsgId);
    List<ImInboundMessageAggregate> findByTenant(String tenantId, int limit);
    void save(ImInboundMessageAggregate msg);
}
