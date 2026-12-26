package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentSkillBindingRepository;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentSkillBindingDao;
import vip.mate.agent.infrastructure.dao.po.AgentSkillBindingPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentSkillBindingRepositoryImpl implements IAgentSkillBindingRepository {

    private final AgentSkillBindingDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentSkillBindingEntity> findBinding(String tenantId, String agentCode, String skillCode) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<AgentSkillBindingPO>()
                        .eq(AgentSkillBindingPO::getTenantId, resolved)
                        .eq(AgentSkillBindingPO::getAgentCode, agentCode)
                        .eq(AgentSkillBindingPO::getSkillCode, skillCode)))
                .map(convertor::toSkillBindingDomain);
    }

    @Override
    public List<AgentSkillBindingEntity> findByAgent(String tenantId, String agentCode) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<AgentSkillBindingPO>()
                        .eq(AgentSkillBindingPO::getTenantId, resolved)
                        .eq(AgentSkillBindingPO::getAgentCode, agentCode))
                .stream().map(convertor::toSkillBindingDomain).toList();
    }

    @Override
    public void save(AgentSkillBindingEntity binding) {
        AgentSkillBindingPO po = convertor.toSkillBindingPO(binding);
        dao.insert(po);
        binding.setId(po.getId());
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
