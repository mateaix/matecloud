package vip.mate.system.authz.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.authz.Zookie;
import vip.mate.base.authz.ZookieSigner;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;
import vip.mate.starter.tenant.core.TenantId;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.dsl.DslParser;
import vip.mate.system.authz.domain.dsl.DslValidator;
import vip.mate.system.authz.domain.dsl.SchemaCompatibilityChecker;
import vip.mate.system.authz.domain.model.AuthzModel;
import vip.mate.system.authz.infrastructure.adapter.AuthzModelCache;
import vip.mate.system.authz.infrastructure.cache.AuthzWatermarkManager;
import vip.mate.system.authz.infrastructure.config.AuthzServerProperties;
import vip.mate.system.authz.infrastructure.dao.AuthzChangelogDao;
import vip.mate.system.authz.infrastructure.dao.AuthzModelDao;
import vip.mate.system.authz.infrastructure.dao.AuthzTenantSeqDao;
import vip.mate.system.authz.infrastructure.dao.AuthzTupleDao;
import vip.mate.system.authz.infrastructure.dao.po.AuthzChangelogPO;
import vip.mate.system.authz.infrastructure.dao.po.AuthzModelPO;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTenantSeqPO;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTuplePO;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Write-side orchestration for ReBAC models and relation tuples (RFC-065 §4.3, §5.4, §8).
 *
 * <p>Uses {@code mate_authz_tenant_seq ... FOR UPDATE} inside the local DB transaction so
 * tenant revision allocation order strictly equals MVCC commit order (eliminates P0-1).
 */
@Slf4j
@RequiredArgsConstructor
public class AuthzCommandService {

    private final AuthzServerProperties properties;
    private final AuthzTenantSeqDao seqDao;
    private final AuthzModelDao modelDao;
    private final AuthzTupleDao tupleDao;
    private final AuthzChangelogDao changelogDao;
    private final TupleQueryPort tupleQueryPort;
    private final AuthzModelCache modelCache;
    private final AuthzWatermarkManager watermarkManager;
    private final DslParser dslParser;
    private final DslValidator dslValidator;
    private final SchemaCompatibilityChecker compatibilityChecker;
    private final ObjectMapper objectMapper;

    @Transactional(rollbackFor = Exception.class)
    public AuthzModel saveDraftModel(String tenantId, String modelVersion, String dslText,
                                     String remark, String operatorId) {
        requireValidTenant(tenantId);
        if (modelVersion == null || modelVersion.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "modelVersion must not be blank");
        }
        AuthzSchema schema = dslParser.parse(dslText);
        dslValidator.validate(schema);

        String astJson = toJson(schema);
        AuthzModelPO existing = modelDao.findByVersion(tenantId, modelVersion.trim());
        if (existing != null) {
            if ("ACTIVE".equals(existing.getStatus())) {
                throw new BizException(AuthzErrorCode.INVALID_DSL.getCode(),
                        "Cannot overwrite ACTIVE model version: " + modelVersion);
            }
            existing.setDslText(dslText);
            existing.setCompiledAstJson(astJson);
            existing.setRemark(remark);
            existing.setStatus("DRAFT");
            modelDao.updateById(existing);
            return new AuthzModel(existing.getId(), tenantId, existing.getModelVersion(),
                    dslText, schema, existing.getStatus());
        }
        AuthzModelPO po = AuthzModelPO.builder()
                .id(newId())
                .tenantId(tenantId)
                .modelVersion(modelVersion.trim())
                .dslText(dslText)
                .compiledAstJson(astJson)
                .status("DRAFT")
                .remark(remark)
                .createdBy(operatorId)
                .build();
        modelDao.insert(po);
        return new AuthzModel(po.getId(), tenantId, po.getModelVersion(), dslText, schema, po.getStatus());
    }

    @Transactional(rollbackFor = Exception.class)
    public WriteTuplesResponse activateModel(String tenantId, String modelVersion, boolean force) {
        requireValidTenant(tenantId);
        AuthzModelPO target = modelDao.findByVersion(tenantId, modelVersion);
        if (target == null) {
            throw new BizException(AuthzErrorCode.ACTIVE_MODEL_NOT_FOUND.getCode(),
                    "Model version not found: " + modelVersion);
        }
        AuthzSchema candidate = dslParser.parse(target.getDslText());
        dslValidator.validate(candidate);

        if (!force) {
            AuthzModel current = modelCache.findActiveOptional(tenantId);
            List<String> conflicts = compatibilityChecker.findConflicts(
                    tenantId, current == null ? null : current.schema(), candidate, tupleQueryPort);
            if (!conflicts.isEmpty()) {
                throw new BizException(AuthzErrorCode.MODEL_INCOMPATIBLE.getCode(),
                        "Model activation blocked due to existing tuples: " + String.join("; ", conflicts));
            }
        }

        long newRev = allocateRevisionLocked(tenantId, true);
        modelDao.archiveActive(tenantId);
        modelDao.markActive(tenantId, modelVersion);

        afterCommit(() -> {
            modelCache.evictTenant(tenantId);
            watermarkManager.onCommitted(tenantId, null, null, true, newRev);
        });
        return buildWriteResponse(tenantId, newRev);
    }

    @Transactional(rollbackFor = Exception.class)
    public WriteTuplesResponse rollbackModel(String tenantId, String modelVersion) {
        return activateModel(tenantId, modelVersion, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public WriteTuplesResponse writeTuples(WriteTuplesRequest request) {
        if (request == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "WriteTuplesRequest must not be null");
        }
        String tenantId = request.getTenantId();
        requireValidTenant(tenantId);

        List<TupleDTO> writes = request.getWrites() == null ? List.of() : request.getWrites();
        List<TupleDTO> deletes = request.getDeletes() == null ? List.of() : request.getDeletes();
        if (writes.isEmpty() && deletes.isEmpty()) {
            long currentRev = watermarkManager.currentGlobalRev(tenantId);
            return buildWriteResponse(tenantId, currentRev);
        }

        // Validate all object/subject refs before touching the sequence lock.
        boolean touchesContainer = false;
        Set<String> touchedObjects = new LinkedHashSet<>();
        for (TupleDTO t : writes) {
            ObjectRef obj = ObjectRef.of(t.getObjectType(), t.getObjectId());
            SubjectRef.parse(formatSubject(t));
            if (properties.isContainerType(obj.type())) {
                touchesContainer = true;
            } else {
                touchedObjects.add(obj.format());
            }
        }
        for (TupleDTO t : deletes) {
            ObjectRef obj = ObjectRef.of(t.getObjectType(), t.getObjectId());
            SubjectRef.parse(formatSubject(t));
            if (properties.isContainerType(obj.type())) {
                touchesContainer = true;
            } else {
                touchedObjects.add(obj.format());
            }
        }

        // Acquire per-tenant row lock BEFORE mutating tuples so commit order == revision order.
        long newRev = allocateRevisionLocked(tenantId, touchesContainer);

        for (TupleDTO dto : writes) {
            upsertTuple(tenantId, dto, newRev, request.getOperatorId(), request.getTraceId());
        }
        for (TupleDTO dto : deletes) {
            deleteTuple(tenantId, dto, newRev, request.getOperatorId(), request.getTraceId());
        }

        final boolean finalTouchesContainer = touchesContainer;
        final Set<String> finalTouchedObjects = touchedObjects;
        afterCommit(() -> {
            if (finalTouchesContainer) {
                watermarkManager.onCommitted(tenantId, null, null, true, newRev);
            }
            for (String objFmt : finalTouchedObjects) {
                int idx = objFmt.indexOf(':');
                watermarkManager.onCommitted(tenantId, objFmt.substring(0, idx), objFmt.substring(idx + 1), false, newRev);
            }
        });

        return buildWriteResponse(tenantId, newRev);
    }

    private long allocateRevisionLocked(String tenantId, boolean bumpOrgRev) {
        seqDao.insertIgnore(tenantId);
        AuthzTenantSeqPO row = seqDao.selectForUpdate(tenantId);
        long curGlobal = (row == null || row.getGlobalRevision() == null) ? 0L : row.getGlobalRevision();
        long curOrg = (row == null || row.getOrgRevision() == null) ? 0L : row.getOrgRevision();
        long nextGlobal = curGlobal + 1L;
        long nextOrg = bumpOrgRev ? nextGlobal : curOrg;
        seqDao.updateRevisions(tenantId, nextGlobal, nextOrg);
        return nextGlobal;
    }

    private void upsertTuple(String tenantId, TupleDTO dto, long rev, String operatorId, String traceId) {
        String subRel = dto.getSubjectRelation() == null ? "" : dto.getSubjectRelation().trim();
        String condName = (dto.getConditionName() == null || dto.getConditionName().isBlank())
                ? null : dto.getConditionName().trim();
        String condJson = (dto.getConditionContext() == null || dto.getConditionContext().isEmpty())
                ? null : toJson(dto.getConditionContext());

        AuthzTuplePO existing = tupleDao.findDirect(
                tenantId, dto.getObjectType(), dto.getObjectId(), dto.getRelation(),
                dto.getSubjectType(), dto.getSubjectId(), subRel);
        if (existing != null) {
            tupleDao.updateConditionAndRevision(existing.getId(), tenantId, condName, condJson, rev);
        } else {
            tupleDao.insert(AuthzTuplePO.builder()
                    .id(newId())
                    .tenantId(tenantId)
                    .objectType(dto.getObjectType())
                    .objectId(dto.getObjectId())
                    .relation(dto.getRelation())
                    .subjectType(dto.getSubjectType())
                    .subjectId(dto.getSubjectId())
                    .subjectRelation(subRel)
                    .conditionName(condName)
                    .conditionContextJson(condJson)
                    .createdRevision(rev)
                    .build());
        }
        recordChangelog(tenantId, rev, "WRITE", dto, subRel, condName, operatorId, traceId);
    }

    private void deleteTuple(String tenantId, TupleDTO dto, long rev, String operatorId, String traceId) {
        String subRel = dto.getSubjectRelation() == null ? "" : dto.getSubjectRelation().trim();
        tupleDao.deleteDirect(tenantId, dto.getObjectType(), dto.getObjectId(), dto.getRelation(),
                dto.getSubjectType(), dto.getSubjectId(), subRel);
        recordChangelog(tenantId, rev, "DELETE", dto, subRel, dto.getConditionName(), operatorId, traceId);
    }

    private void recordChangelog(String tenantId, long rev, String op, TupleDTO dto,
                                 String subRel, String condName, String operatorId, String traceId) {
        changelogDao.insert(AuthzChangelogPO.builder()
                .id(newId())
                .tenantId(tenantId)
                .revision(rev)
                .op(op)
                .objectType(dto.getObjectType())
                .objectId(dto.getObjectId())
                .relation(dto.getRelation())
                .subjectType(dto.getSubjectType())
                .subjectId(dto.getSubjectId())
                .subjectRelation(subRel)
                .conditionName(condName)
                .operatorId(operatorId)
                .traceId(traceId)
                .build());
    }

    private WriteTuplesResponse buildWriteResponse(String tenantId, long rev) {
        Zookie zookie = ZookieSigner.sign(requireZookieSecret(), tenantId, rev);
        return WriteTuplesResponse.builder()
                .revision(rev)
                .zookie(zookie.token())
                .build();
    }

    private String requireZookieSecret() {
        String secret = properties.getZookieSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("mate.rebac.zookie-secret is not configured");
        }
        return secret;
    }

    private void afterCommit(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "Failed to serialize JSON: " + e.getMessage());
        }
    }

    static String formatSubject(TupleDTO dto) {
        String rel = dto.getSubjectRelation();
        if (rel == null || rel.isBlank()) {
            return dto.getSubjectType() + ":" + dto.getSubjectId();
        }
        return dto.getSubjectType() + ":" + dto.getSubjectId() + "#" + rel.trim();
    }

    public static void requireValidTenant(String tenantId) {
        if (!TenantId.isValid(tenantId)) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Missing or invalid tenantId: " + tenantId);
        }
    }

    private static String newId() {
        try {
            return SnowflakeUtil.newSnowflakeId();
        } catch (Exception ignored) {
            return UUID.randomUUID().toString().replace("-", "");
        }
    }
}
