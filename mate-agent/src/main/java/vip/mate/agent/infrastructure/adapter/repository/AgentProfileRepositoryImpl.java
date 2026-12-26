package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentProfileDao;
import vip.mate.agent.infrastructure.dao.po.AgentProfilePO;
import vip.mate.agent.types.enums.AgentKind;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentProfileRepositoryImpl implements IAgentProfileRepository {

    private final AgentProfileDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentProfileAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toProfileDomain);
    }

    @Override
    public Optional<AgentProfileAggregate> findByCode(String code) {
        AgentProfilePO po = dao.selectOne(new LambdaQueryWrapper<AgentProfilePO>()
                .eq(AgentProfilePO::getCode, code));
        return Optional.ofNullable(po).map(convertor::toProfileDomain);
    }

    @Override
    public List<AgentProfileAggregate> findAll(AgentKind kind, Boolean enabledOnly) {
        LambdaQueryWrapper<AgentProfilePO> q = new LambdaQueryWrapper<>();
        if (kind != null) {
            q.eq(AgentProfilePO::getKind, kind.name());
        }
        if (Boolean.TRUE.equals(enabledOnly)) {
            q.eq(AgentProfilePO::getEnabled, 1);
        }
        q.orderByAsc(AgentProfilePO::getSort).orderByAsc(AgentProfilePO::getCreatedAt);
        return dao.selectList(q).stream().map(convertor::toProfileDomain).toList();
    }

    @Override
    public List<AgentProfileAggregate> findVisible(String tenantId, AgentKind kind, Boolean enabledOnly) {
        LambdaQueryWrapper<AgentProfilePO> q = new LambdaQueryWrapper<>();
        if (tenantId == null || tenantId.isBlank() || "0".equals(tenantId)) {
            q.eq(AgentProfilePO::getTenantId, "0");
        } else {
            q.in(AgentProfilePO::getTenantId, List.of("0", tenantId));
        }
        if (kind != null) {
            q.eq(AgentProfilePO::getKind, kind.name());
        }
        if (Boolean.TRUE.equals(enabledOnly)) {
            q.eq(AgentProfilePO::getEnabled, 1);
        }
        q.orderByAsc(AgentProfilePO::getSort).orderByAsc(AgentProfilePO::getCreatedAt);
        return dao.selectList(q).stream().map(convertor::toProfileDomain).toList();
    }

    @Override
    public void save(AgentProfileAggregate profile) {
        AgentProfilePO po = convertor.toProfilePO(profile);
        dao.insert(po);
        profile.setId(po.getId());
    }

    @Override
    public void update(AgentProfileAggregate profile) {
        dao.updateById(convertor.toProfilePO(profile));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
