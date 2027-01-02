package vip.mate.agent.infrastructure.authz;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import vip.mate.agent.infrastructure.dao.AuthzOutboxDao;
import vip.mate.agent.infrastructure.dao.po.AuthzOutboxPO;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.RelationTuple;
import vip.mate.base.authz.SubjectRef;
import vip.mate.starter.distribute.util.SnowflakeUtil;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Transactional Outbox persistence and idempotent replay for {@code mate-agent} ReBAC writes
 * (RFC-065 §8.1).
 */
@Slf4j
@Service
public class AgentRebacOutboxService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_DEAD = "DEAD";
    private static final int MAX_RETRIES = 8;

    private final AuthzOutboxDao outboxDao;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<RebacTemplate> rebacTemplateProvider;

    public AgentRebacOutboxService(AuthzOutboxDao outboxDao,
                                   ObjectMapper objectMapper,
                                   ObjectProvider<RebacTemplate> rebacTemplateProvider) {
        this.outboxDao = outboxDao;
        this.objectMapper = objectMapper;
        this.rebacTemplateProvider = rebacTemplateProvider;
    }

    public AuthzOutboxPO recordPending(String tenantId, String bizKey, WriteTuplesRequest request) {
        AuthzOutboxPO existing = outboxDao.findByBizKey(tenantId, bizKey);
        String payload = toJson(request);
        if (existing != null) {
            return existing;
        }
        AuthzOutboxPO po = AuthzOutboxPO.builder()
                .id(newId())
                .tenantId(tenantId)
                .bizKey(bizKey)
                .payloadJson(payload)
                .status(STATUS_PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
        outboxDao.insert(po);
        return po;
    }

    public void markSent(String id) {
        if (id != null) {
            outboxDao.markSent(id, LocalDateTime.now());
        }
    }

    public void recordFailure(String id, int previousRetries, String errorMessage) {
        if (id == null) {
            return;
        }
        int nextRetry = previousRetries + 1;
        String status = nextRetry >= MAX_RETRIES ? STATUS_DEAD : STATUS_PENDING;
        long backoffSeconds = Math.min(3600L, 1L << Math.min(nextRetry, 10));
        String truncatedError = errorMessage == null ? "" : (errorMessage.length() > 500
                ? errorMessage.substring(0, 500) : errorMessage);
        outboxDao.markFailed(id, status, nextRetry, LocalDateTime.now().plusSeconds(backoffSeconds),
                truncatedError, LocalDateTime.now());
    }

    /**
     * Replays due {@code PENDING} outbox entries idempotently. Returns count of successfully sent entries.
     */
    public int replayPending(int batchSize) {
        RebacTemplate template = rebacTemplateProvider == null ? null : rebacTemplateProvider.getIfAvailable();
        if (template == null) {
            return 0;
        }
        List<AuthzOutboxPO> due = outboxDao.findDuePending(LocalDateTime.now(), Math.max(batchSize, 1));
        int sent = 0;
        for (AuthzOutboxPO po : due) {
            try {
                WriteTuplesRequest req = objectMapper.readValue(po.getPayloadJson(), WriteTuplesRequest.class);
                List<RelationTuple> writes = toDomainTuples(req.getWrites());
                List<RelationTuple> deletes = toDomainTuples(req.getDeletes());
                template.writeTuples(req.getTenantId(), writes, deletes, req.getOperatorId(), req.getTraceId());
                markSent(po.getId());
                sent++;
            } catch (Exception e) {
                log.warn("[rebac-outbox] Replay failed for id={}, bizKey={}: {}",
                        po.getId(), po.getBizKey(), e.getMessage());
                recordFailure(po.getId(), po.getRetryCount() == null ? 0 : po.getRetryCount(), e.getMessage());
            }
        }
        return sent;
    }

    private static List<RelationTuple> toDomainTuples(List<TupleDTO> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return List.of();
        }
        return dtos.stream().map(dto -> {
            SubjectRef subject = (dto.getSubjectRelation() == null || dto.getSubjectRelation().isBlank())
                    ? SubjectRef.of(dto.getSubjectType(), dto.getSubjectId())
                    : SubjectRef.ofUserset(dto.getSubjectType(), dto.getSubjectId(), dto.getSubjectRelation());
            return RelationTuple.of(
                    ObjectRef.of(dto.getObjectType(), dto.getObjectId()),
                    dto.getRelation(),
                    subject,
                    dto.getConditionName(),
                    dto.getConditionContext());
        }).toList();
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize ReBAC outbox payload", e);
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
