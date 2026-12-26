package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;

import java.util.List;
import java.util.Optional;

public interface IKnowledgeDocRepository {
    Optional<KnowledgeDocEntity> findById(String id);
    List<KnowledgeDocEntity> findVisible(String tenantId, String category);
    void save(KnowledgeDocEntity doc);
    void deleteById(String id);
}
