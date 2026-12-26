package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentAttachmentRepository;
import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentAttachmentDao;
import vip.mate.agent.infrastructure.dao.po.AgentAttachmentPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentAttachmentRepositoryImpl implements IAgentAttachmentRepository {

    private final AgentAttachmentDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentAttachmentAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toAttachmentDomain);
    }

    @Override
    public Optional<AgentAttachmentAggregate> findByTenantAndSha(String tenantId, String sha256Hex) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<AgentAttachmentPO>()
                        .eq(AgentAttachmentPO::getTenantId, resolved)
                        .eq(AgentAttachmentPO::getSha256Hex, sha256Hex)))
                .map(convertor::toAttachmentDomain);
    }

    @Override
    public List<AgentAttachmentAggregate> findByTenant(String tenantId, String taskId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        LambdaQueryWrapper<AgentAttachmentPO> qw = new LambdaQueryWrapper<AgentAttachmentPO>()
                .eq(AgentAttachmentPO::getTenantId, resolved)
                .orderByDesc(AgentAttachmentPO::getCreatedAt);
        if (taskId != null && !taskId.isBlank()) {
            qw.eq(AgentAttachmentPO::getTaskId, taskId);
        }
        return dao.selectList(qw).stream().map(convertor::toAttachmentDomain).toList();
    }

    @Override
    public void save(AgentAttachmentAggregate attachment) {
        AgentAttachmentPO po = convertor.toAttachmentPO(attachment);
        dao.insert(po);
        attachment.setId(po.getId());
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
