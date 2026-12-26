package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IImInboundMessageRepository;
import vip.mate.agent.domain.model.aggregate.ImInboundMessageAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ImInboundMessageDao;
import vip.mate.agent.infrastructure.dao.po.ImInboundMessagePO;
import vip.mate.agent.types.enums.ImInboundChannel;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ImInboundMessageRepositoryImpl implements IImInboundMessageRepository {

    private final ImInboundMessageDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<ImInboundMessageAggregate> findByChannelAndExternalId(ImInboundChannel channel, String externalMsgId) {
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<ImInboundMessagePO>()
                        .eq(ImInboundMessagePO::getChannel, channel.name())
                        .eq(ImInboundMessagePO::getExternalMsgId, externalMsgId)))
                .map(convertor::toImInboundDomain);
    }

    @Override
    public List<ImInboundMessageAggregate> findByTenant(String tenantId, int limit) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        int cap = Math.max(1, Math.min(limit, 200));
        return dao.selectList(new LambdaQueryWrapper<ImInboundMessagePO>()
                        .eq(ImInboundMessagePO::getTenantId, resolved)
                        .orderByDesc(ImInboundMessagePO::getCreatedAt)
                        .last("LIMIT " + cap))
                .stream().map(convertor::toImInboundDomain).toList();
    }

    @Override
    public void save(ImInboundMessageAggregate msg) {
        ImInboundMessagePO po = convertor.toImInboundPO(msg);
        dao.insert(po);
        msg.setId(po.getId());
    }
}
