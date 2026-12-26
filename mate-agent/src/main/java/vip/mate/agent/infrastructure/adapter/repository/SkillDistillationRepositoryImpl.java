package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ISkillDistillationRepository;
import vip.mate.agent.domain.model.aggregate.SkillDistillationAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.SkillDistillationDao;
import vip.mate.agent.infrastructure.dao.po.SkillDistillationPO;
import vip.mate.agent.types.enums.DistillationStatus;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SkillDistillationRepositoryImpl implements ISkillDistillationRepository {

    private final SkillDistillationDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<SkillDistillationAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toDistillationDomain);
    }

    @Override
    public List<SkillDistillationAggregate> findByTenant(String tenantId, DistillationStatus status) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        LambdaQueryWrapper<SkillDistillationPO> qw = new LambdaQueryWrapper<SkillDistillationPO>()
                .eq(SkillDistillationPO::getTenantId, resolved)
                .orderByDesc(SkillDistillationPO::getCreatedAt);
        if (status != null) {
            qw.eq(SkillDistillationPO::getStatus, status.name());
        }
        return dao.selectList(qw).stream().map(convertor::toDistillationDomain).toList();
    }

    @Override
    public void save(SkillDistillationAggregate aggregate) {
        SkillDistillationPO po = convertor.toDistillationPO(aggregate);
        dao.insert(po);
        aggregate.setId(po.getId());
    }

    @Override
    public void update(SkillDistillationAggregate aggregate) {
        dao.updateById(convertor.toDistillationPO(aggregate));
    }
}
