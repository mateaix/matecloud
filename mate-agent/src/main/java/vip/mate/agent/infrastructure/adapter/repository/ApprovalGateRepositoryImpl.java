package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ApprovalGateDao;
import vip.mate.agent.infrastructure.dao.po.ApprovalGatePO;
import vip.mate.agent.types.enums.ApprovalStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class ApprovalGateRepositoryImpl implements IApprovalGateRepository {

    private final ApprovalGateDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<ApprovalGateAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toApprovalDomain);
    }

    @Override
    public List<ApprovalGateAggregate> findByTaskId(String taskId) {
        return dao.selectList(new LambdaQueryWrapper<ApprovalGatePO>()
                        .eq(ApprovalGatePO::getTaskId, taskId)
                        .orderByAsc(ApprovalGatePO::getCreatedAt))
                .stream().map(convertor::toApprovalDomain).toList();
    }

    @Override
    public List<ApprovalGateAggregate> findByStatus(String tenantId, ApprovalStatus status) {
        LambdaQueryWrapper<ApprovalGatePO> q = new LambdaQueryWrapper<>();
        if (tenantId != null && !tenantId.isBlank()) {
            q.eq(ApprovalGatePO::getTenantId, tenantId);
        }
        if (status != null) {
            q.eq(ApprovalGatePO::getStatus, status.name());
        }
        q.orderByDesc(ApprovalGatePO::getCreatedAt);
        return dao.selectList(q).stream().map(convertor::toApprovalDomain).toList();
    }

    @Override
    public Set<String> findSessionApprovedTools(String taskId) {
        return dao.selectList(new LambdaQueryWrapper<ApprovalGatePO>()
                        .eq(ApprovalGatePO::getTaskId, taskId)
                        .eq(ApprovalGatePO::getStatus, ApprovalStatus.APPROVED_SESSION.name()))
                .stream()
                .map(ApprovalGatePO::getToolName)
                .collect(Collectors.toSet());
    }

    @Override
    public void save(ApprovalGateAggregate gate) {
        ApprovalGatePO po = convertor.toApprovalPO(gate);
        dao.insert(po);
        gate.setId(po.getId());
    }

    @Override
    public void update(ApprovalGateAggregate gate) {
        dao.updateById(convertor.toApprovalPO(gate));
    }
}
