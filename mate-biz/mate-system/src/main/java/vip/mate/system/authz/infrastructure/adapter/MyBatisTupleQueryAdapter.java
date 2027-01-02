package vip.mate.system.authz.infrastructure.adapter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import vip.mate.base.authz.SubjectRef;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.model.StoredTuple;
import vip.mate.system.authz.infrastructure.cache.LeopardClosureCache;
import vip.mate.system.authz.infrastructure.dao.AuthzTupleDao;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTuplePO;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * MyBatis Plus implementation of {@link TupleQueryPort} with explicit {@code tenantId} binding.
 */
@Slf4j
@RequiredArgsConstructor
public class MyBatisTupleQueryAdapter implements TupleQueryPort {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final AuthzTupleDao tupleDao;
    private final LeopardClosureCache closureCache;
    private final ObjectMapper objectMapper;

    @Override
    public Optional<StoredTuple> findDirectTuple(String tenantId, String objectType, String objectId, String relation,
                                                 String subjectType, String subjectId, String subjectRelation) {
        AuthzTuplePO po = tupleDao.findDirect(
                tenantId, objectType, objectId, relation, subjectType, subjectId,
                subjectRelation == null ? "" : subjectRelation);
        return Optional.ofNullable(po).map(this::toDomain);
    }

    @Override
    public List<StoredTuple> findByObjectAndRelation(String tenantId, String objectType, String objectId, String relation) {
        return tupleDao.findByObjectAndRelation(tenantId, objectType, objectId, relation)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<StoredTuple> findByObjectsAndRelation(String tenantId, String objectType,
                                                      Collection<String> objectIds, String relation) {
        if (objectIds == null || objectIds.isEmpty()) {
            return List.of();
        }
        return tupleDao.findByObjectsAndRelation(tenantId, objectType, objectIds, relation)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<StoredTuple> findBySubject(String tenantId, String subjectType, String subjectId,
                                           String subjectRelation, String objectTypeFilter,
                                           String relationFilter, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return tupleDao.findBySubject(tenantId, subjectType, subjectId,
                        subjectRelation == null ? "" : subjectRelation,
                        objectTypeFilter, relationFilter, limit)
                .stream().map(this::toDomain).toList();
    }

    @Override
    public Set<String> findSubjectClosure(String tenantId, SubjectRef subject) {
        return closureCache == null ? Collections.emptySet() : closureCache.getClosure(tenantId, subject);
    }

    @Override
    public boolean existsByObjectType(String tenantId, String objectType) {
        return tupleDao.countByObjectType(tenantId, objectType) > 0;
    }

    @Override
    public boolean existsByObjectTypeAndRelation(String tenantId, String objectType, String relation) {
        return tupleDao.countByObjectTypeAndRelation(tenantId, objectType, relation) > 0;
    }

    private StoredTuple toDomain(AuthzTuplePO po) {
        Map<String, Object> ctx = Collections.emptyMap();
        String json = po.getConditionContextJson();
        if (json != null && !json.isBlank()) {
            try {
                ctx = objectMapper.readValue(json, MAP_TYPE);
            } catch (Exception e) {
                log.warn("[authz] Failed to parse condition_context_json for tuple id={}: {}", po.getId(), e.getMessage());
            }
        }
        return new StoredTuple(
                po.getObjectType(),
                po.getObjectId(),
                po.getRelation(),
                po.getSubjectType(),
                po.getSubjectId(),
                po.getSubjectRelation(),
                po.getConditionName(),
                ctx,
                po.getCreatedRevision() == null ? 0L : po.getCreatedRevision()
        );
    }
}
