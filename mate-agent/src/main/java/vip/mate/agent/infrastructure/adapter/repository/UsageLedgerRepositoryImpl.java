package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IUsageLedgerRepository;
import vip.mate.agent.domain.model.entity.UsageLedgerEntry;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.UsageLedgerDao;
import vip.mate.agent.infrastructure.dao.po.UsageLedgerPO;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class UsageLedgerRepositoryImpl implements IUsageLedgerRepository {

    private final UsageLedgerDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public List<UsageLedgerEntry> findByTenant(String tenantId, int limit) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        int cap = Math.max(1, Math.min(limit, 1000));
        return dao.selectList(new LambdaQueryWrapper<UsageLedgerPO>()
                        .eq(UsageLedgerPO::getTenantId, resolved)
                        .orderByDesc(UsageLedgerPO::getCreatedAt)
                        .last("LIMIT " + cap))
                .stream().map(convertor::toUsageDomain).toList();
    }

    @Override
    public void save(UsageLedgerEntry entry) {
        UsageLedgerPO po = convertor.toUsagePO(entry);
        dao.insert(po);
        entry.setId(po.getId());
    }
}
