package vip.mate.starter.rebac.core;

import lombok.RequiredArgsConstructor;
import vip.mate.api.authz.dto.BatchCheckItem;
import vip.mate.api.authz.dto.BatchCheckRequest;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ExpandRequest;
import vip.mate.api.authz.dto.ExpandResponse;
import vip.mate.api.authz.dto.ListObjectsRequest;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.RelationTuple;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.starter.rebac.client.RebacClientPort;
import vip.mate.starter.rebac.config.RebacProperties;

import java.util.List;
import java.util.Map;

/**
 * High-level programmatic API for ReBAC authorization checks and tuple mutations.
 */
@RequiredArgsConstructor
public class RebacTemplate {

    private final RebacClientPort client;
    private final RebacProperties properties;

    public boolean check(String tenantId, ObjectRef object, String relation, SubjectRef subject) {
        return check(tenantId, object, relation, subject, properties.getDefaultConsistency(), null, null).isAllowed();
    }

    public CheckResponse check(String tenantId, ObjectRef object, String relation, SubjectRef subject,
                               ConsistencyLevel consistency, String zookie, Map<String, Object> context) {
        ConsistencyLevel level = consistency == null ? properties.getDefaultConsistency() : consistency;
        if (level == ConsistencyLevel.MINIMIZE_LATENCY && zookie != null && !zookie.isBlank()) {
            level = ConsistencyLevel.AT_LEAST_AS_FRESH;
        }
        return client.check(CheckRequest.builder()
                .tenantId(tenantId)
                .objectType(object.type())
                .objectId(object.id())
                .relation(relation)
                .subjectType(subject.type())
                .subjectId(subject.id())
                .subjectRelation(subject.relation())
                .consistency(level)
                .zookie(zookie)
                .context(context)
                .build());
    }

    public void require(String tenantId, ObjectRef object, String relation, SubjectRef subject,
                        ConsistencyLevel consistency, String zookie, Map<String, Object> context) {
        CheckResponse res = check(tenantId, object, relation, subject, consistency, zookie, context);
        if (res == null || !res.isAllowed()) {
            throw new BizException(AuthzErrorCode.ACCESS_DENIED.getCode(),
                    "Access denied: " + subject + " lacks '" + relation + "' on " + object);
        }
    }

    public BatchCheckResponse batchCheck(String tenantId, List<BatchCheckItem> items,
                                         ConsistencyLevel consistency, String zookie) {
        return client.batchCheck(BatchCheckRequest.builder()
                .tenantId(tenantId)
                .consistency(consistency == null ? properties.getDefaultConsistency() : consistency)
                .zookie(zookie)
                .items(items)
                .build());
    }

    public WriteTuplesResponse grant(String tenantId, RelationTuple tuple, String operatorId) {
        return writeTuples(tenantId, List.of(tuple), List.of(), operatorId, null);
    }

    public WriteTuplesResponse revoke(String tenantId, RelationTuple tuple, String operatorId) {
        return writeTuples(tenantId, List.of(), List.of(tuple), operatorId, null);
    }

    public WriteTuplesResponse writeTuples(String tenantId,
                                           List<RelationTuple> writes,
                                           List<RelationTuple> deletes,
                                           String operatorId,
                                           String traceId) {
        return client.writeTuples(WriteTuplesRequest.builder()
                .tenantId(tenantId)
                .writes(writes == null ? List.of() : writes.stream().map(RebacTemplate::toDto).toList())
                .deletes(deletes == null ? List.of() : deletes.stream().map(RebacTemplate::toDto).toList())
                .operatorId(operatorId)
                .traceId(traceId)
                .build());
    }

    public ListObjectsResponse listObjectIds(String tenantId, String objectType, String relation,
                                             SubjectRef subject, Integer limit, String zookie) {
        int effectiveLimit = (limit == null || limit <= 0)
                ? properties.getListObjectsMaxLimit()
                : Math.min(limit, properties.getListObjectsMaxLimit());
        return client.listObjects(ListObjectsRequest.builder()
                .tenantId(tenantId)
                .objectType(objectType)
                .relation(relation)
                .subjectType(subject.type())
                .subjectId(subject.id())
                .subjectRelation(subject.relation())
                .consistency(zookie == null ? properties.getDefaultConsistency() : ConsistencyLevel.AT_LEAST_AS_FRESH)
                .zookie(zookie)
                .limit(effectiveLimit)
                .build());
    }

    public ExpandResponse expand(String tenantId, ObjectRef object, String relation, String zookie) {
        return client.expand(ExpandRequest.builder()
                .tenantId(tenantId)
                .objectType(object.type())
                .objectId(object.id())
                .relation(relation)
                .consistency(zookie == null ? properties.getDefaultConsistency() : ConsistencyLevel.AT_LEAST_AS_FRESH)
                .zookie(zookie)
                .build());
    }

    private static TupleDTO toDto(RelationTuple t) {
        return TupleDTO.builder()
                .objectType(t.object().type())
                .objectId(t.object().id())
                .relation(t.relation())
                .subjectType(t.subject().type())
                .subjectId(t.subject().id())
                .subjectRelation(t.subject().relation())
                .conditionName(t.conditionName())
                .conditionContext(t.conditionContext())
                .build();
    }
}
