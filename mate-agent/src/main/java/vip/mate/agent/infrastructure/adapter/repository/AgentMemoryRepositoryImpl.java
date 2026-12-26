package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentMemoryRepository;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentMemoryDao;
import vip.mate.agent.infrastructure.dao.po.AgentMemoryPO;
import vip.mate.agent.types.enums.MemoryTier;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentMemoryRepositoryImpl implements IAgentMemoryRepository {

    private final AgentMemoryDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentMemoryAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toMemoryDomain);
    }

    @Override
    public List<AgentMemoryAggregate> findVisible(String tenantId, String agentCode, MemoryTier tier) {
        LambdaQueryWrapper<AgentMemoryPO> q = new LambdaQueryWrapper<>();
        if (tenantId == null || tenantId.isBlank() || "0".equals(tenantId)) {
            q.eq(AgentMemoryPO::getTenantId, "0");
        } else {
            q.in(AgentMemoryPO::getTenantId, List.of("0", tenantId));
        }
        if (agentCode != null && !agentCode.isBlank()) {
            q.in(AgentMemoryPO::getAgentCode, List.of("*", agentCode.trim()));
        }
        if (tier != null) {
            q.eq(AgentMemoryPO::getTier, tier.name());
        }
        q.orderByDesc(AgentMemoryPO::getPinned).orderByDesc(AgentMemoryPO::getImportance);
        return dao.selectList(q).stream().map(convertor::toMemoryDomain).toList();
    }

    @Override
    public void save(AgentMemoryAggregate memory) {
        AgentMemoryPO po = convertor.toMemoryPO(memory);
        dao.insert(po);
        memory.setId(po.getId());
    }

    @Override
    public void update(AgentMemoryAggregate memory) {
        dao.updateById(convertor.toMemoryPO(memory));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
