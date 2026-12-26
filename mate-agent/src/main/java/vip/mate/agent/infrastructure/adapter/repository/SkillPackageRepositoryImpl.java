package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ISkillPackageRepository;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.SkillPackageDao;
import vip.mate.agent.infrastructure.dao.po.SkillPackagePO;
import vip.mate.agent.types.enums.ResourceShareScope;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SkillPackageRepositoryImpl implements ISkillPackageRepository {

    private final SkillPackageDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<SkillPackageAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toSkillDomain);
    }

    @Override
    public Optional<SkillPackageAggregate> findByCode(String code) {
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<SkillPackagePO>()
                .eq(SkillPackagePO::getCode, code))).map(convertor::toSkillDomain);
    }

    @Override
    public List<SkillPackageAggregate> findVisible(String tenantId, String category, ResourceShareScope scope) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        LambdaQueryWrapper<SkillPackagePO> q = new LambdaQueryWrapper<>();
        if ("0".equals(resolved)) {
            q.eq(SkillPackagePO::getTenantId, "0");
        } else {
            q.and(w -> w.eq(SkillPackagePO::getTenantId, resolved)
                    .or().eq(SkillPackagePO::getShareScope, ResourceShareScope.GLOBAL.name()));
        }
        if (category != null && !category.isBlank()) {
            q.eq(SkillPackagePO::getCategory, category.trim());
        }
        if (scope != null) {
            q.eq(SkillPackagePO::getShareScope, scope.name());
        }
        q.orderByDesc(SkillPackagePO::getInstallCount);
        return dao.selectList(q).stream().map(convertor::toSkillDomain).toList();
    }

    @Override
    public void save(SkillPackageAggregate skill) {
        SkillPackagePO po = convertor.toSkillPO(skill);
        dao.insert(po);
        skill.setId(po.getId());
    }

    @Override
    public void update(SkillPackageAggregate skill) {
        dao.updateById(convertor.toSkillPO(skill));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
