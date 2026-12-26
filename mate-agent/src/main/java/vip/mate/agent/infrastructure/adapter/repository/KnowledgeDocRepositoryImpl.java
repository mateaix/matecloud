package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IKnowledgeDocRepository;
import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.KnowledgeDocDao;
import vip.mate.agent.infrastructure.dao.po.KnowledgeDocPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class KnowledgeDocRepositoryImpl implements IKnowledgeDocRepository {

    private final KnowledgeDocDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<KnowledgeDocEntity> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toKnowledgeDomain);
    }

    @Override
    public List<KnowledgeDocEntity> findVisible(String tenantId, String category) {
        LambdaQueryWrapper<KnowledgeDocPO> q = new LambdaQueryWrapper<>();
        if (tenantId == null || tenantId.isBlank() || "0".equals(tenantId)) {
            q.eq(KnowledgeDocPO::getTenantId, "0");
        } else {
            q.in(KnowledgeDocPO::getTenantId, List.of("0", tenantId));
        }
        if (category != null && !category.isBlank()) {
            q.eq(KnowledgeDocPO::getCategory, category.trim());
        }
        q.orderByDesc(KnowledgeDocPO::getCreatedAt);
        return dao.selectList(q).stream().map(convertor::toKnowledgeDomain).toList();
    }

    @Override
    public void save(KnowledgeDocEntity doc) {
        KnowledgeDocPO po = convertor.toKnowledgePO(doc);
        dao.insert(po);
        doc.setId(po.getId());
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
