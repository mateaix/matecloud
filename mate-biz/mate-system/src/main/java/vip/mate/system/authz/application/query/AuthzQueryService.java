package vip.mate.system.authz.application.query;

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
import vip.mate.api.authz.dto.UsersetTreeNode;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.authz.ZookieSigner;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.application.command.AuthzCommandService;
import vip.mate.system.authz.domain.evaluator.BatchCheckEvaluator;
import vip.mate.system.authz.domain.evaluator.CheckEvaluator;
import vip.mate.system.authz.domain.evaluator.ExpandEvaluator;
import vip.mate.system.authz.domain.evaluator.ListObjectsEvaluator;
import vip.mate.system.authz.domain.model.AuthzModel;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.domain.model.EvalOptions;
import vip.mate.system.authz.domain.model.EvalTreeNode;
import vip.mate.system.authz.domain.model.ListObjectsEvalResult;
import vip.mate.system.authz.infrastructure.adapter.AuthzModelCache;
import vip.mate.system.authz.infrastructure.cache.AuthzCheckCache;
import vip.mate.system.authz.infrastructure.cache.AuthzWatermarkManager;
import vip.mate.system.authz.infrastructure.config.AuthzServerProperties;
import vip.mate.system.authz.infrastructure.metrics.AuthzMetrics;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Read-side orchestration for ReBAC Check / BatchCheck / ListObjects / Expand (RFC-065 §6.3).
 */
@RequiredArgsConstructor
public class AuthzQueryService {

    private final AuthzServerProperties properties;
    private final AuthzModelCache modelCache;
    private final AuthzWatermarkManager watermarkManager;
    private final AuthzCheckCache checkCache;
    private final CheckEvaluator checkEvaluator;
    private final BatchCheckEvaluator batchCheckEvaluator;
    private final ExpandEvaluator expandEvaluator;
    private final ListObjectsEvaluator listObjectsEvaluator;
    private final AuthzMetrics metrics;

    public CheckResponse check(CheckRequest req) {
        if (req == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "CheckRequest must not be null");
        }
        String tenantId = req.getTenantId();
        AuthzCommandService.requireValidTenant(tenantId);
        ObjectRef obj = ObjectRef.of(req.getObjectType(), req.getObjectId());
        SubjectRef sub = buildSubject(req.getSubjectType(), req.getSubjectId(), req.getSubjectRelation());
        ConsistencyLevel level = req.getConsistency() == null ? ConsistencyLevel.MINIMIZE_LATENCY : req.getConsistency();

        long startNanos = System.nanoTime();
        Instant now = Instant.now();
        boolean bypassCache = shouldBypassCache(tenantId, level, req.getZookie(), obj.type(), obj.id());
        AuthzModel model = modelCache.requireActiveModel(tenantId);
        EvalOptions options = new EvalOptions(
                properties.getMaxDepth(), properties.getMaxNodesVisited(),
                properties.getMaxTuplesScanned(), req.isDebugTrace());

        final CheckEvalResult evalRes;
        final String tier;
        boolean hasRuntimeContext = req.getContext() != null && !req.getContext().isEmpty();
        if (bypassCache || req.isDebugTrace() || hasRuntimeContext) {
            evalRes = checkEvaluator.evaluate(tenantId, model.schema(), obj, req.getRelation(),
                    sub, req.getContext(), now, options);
            tier = "DB";
        } else {
            AuthzCheckCache.LookupResult lookup = checkCache.getOrCompute(
                    tenantId, model.modelVersion(), obj.type(), obj.id(),
                    req.getRelation(), sub.format(), now,
                    () -> checkEvaluator.evaluate(tenantId, model.schema(), obj, req.getRelation(),
                            sub, req.getContext(), now, options));
            evalRes = lookup.result();
            tier = lookup.tier();
        }

        long resolvedRev = watermarkManager.snapshot(tenantId, obj.type(), obj.id()).globalRev();
        metrics.recordCheck(evalRes.allowed(), level.name(), tier,
                Duration.ofNanos(System.nanoTime() - startNanos),
                evalRes.maxDepthReached(), evalRes.nodesVisited());

        return CheckResponse.builder()
                .allowed(evalRes.allowed())
                .validUntilEpochMs(evalRes.validUntil() == null ? null : evalRes.validUntil().toEpochMilli())
                .resolvedRevision(resolvedRev)
                .cacheTier(tier)
                .trace(evalRes.trace())
                .build();
    }

    public BatchCheckResponse batchCheck(BatchCheckRequest req) {
        if (req == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "BatchCheckRequest must not be null");
        }
        String tenantId = req.getTenantId();
        AuthzCommandService.requireValidTenant(tenantId);
        ConsistencyLevel level = req.getConsistency() == null ? ConsistencyLevel.MINIMIZE_LATENCY : req.getConsistency();
        if (level == ConsistencyLevel.AT_LEAST_AS_FRESH && req.getZookie() != null && !req.getZookie().isBlank()) {
            verifyZookieAndBounds(tenantId, req.getZookie());
        }
        AuthzModel model = modelCache.requireActiveModel(tenantId);
        List<BatchCheckEvaluator.BatchItem> items = new ArrayList<>();
        if (req.getItems() != null) {
            for (BatchCheckItem item : req.getItems()) {
                items.add(new BatchCheckEvaluator.BatchItem(
                        item.getKey(),
                        ObjectRef.of(item.getObjectType(), item.getObjectId()),
                        item.getRelation(),
                        buildSubject(item.getSubjectType(), item.getSubjectId(), item.getSubjectRelation())
                ));
            }
        }
        EvalOptions options = new EvalOptions(
                properties.getMaxDepth(), properties.getMaxNodesVisited(),
                properties.getMaxTuplesScanned(), false);
        Map<String, Boolean> map = batchCheckEvaluator.evaluate(
                tenantId, model.schema(), items, Map.of(), Instant.now(), options);
        long resolvedRev = watermarkManager.currentGlobalRev(tenantId);
        return BatchCheckResponse.builder()
                .results(map)
                .resolvedRevision(resolvedRev)
                .build();
    }

    public ListObjectsResponse listObjects(ListObjectsRequest req) {
        if (req == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "ListObjectsRequest must not be null");
        }
        String tenantId = req.getTenantId();
        AuthzCommandService.requireValidTenant(tenantId);
        ConsistencyLevel level = req.getConsistency() == null ? ConsistencyLevel.MINIMIZE_LATENCY : req.getConsistency();
        if (level == ConsistencyLevel.AT_LEAST_AS_FRESH && req.getZookie() != null && !req.getZookie().isBlank()) {
            verifyZookieAndBounds(tenantId, req.getZookie());
        }
        AuthzModel model = modelCache.requireActiveModel(tenantId);
        SubjectRef sub = buildSubject(req.getSubjectType(), req.getSubjectId(), req.getSubjectRelation());
        int limit = req.getLimit() == null || req.getLimit() <= 0
                ? properties.getListObjectsMaxLimit()
                : Math.min(req.getLimit(), properties.getListObjectsMaxLimit());
        EvalOptions options = new EvalOptions(
                properties.getMaxDepth(), properties.getMaxNodesVisited(),
                properties.getMaxTuplesScanned(), false);

        ListObjectsEvalResult res = listObjectsEvaluator.listObjects(
                tenantId, model.schema(), req.getObjectType(), req.getRelation(),
                sub, limit, req.getContext(), Instant.now(), options);
        metrics.recordListObjectsScanned(res.tuplesScanned(), res.truncated());
        return ListObjectsResponse.builder()
                .objectIds(res.objectIds())
                .truncated(res.truncated())
                .resolvedRevision(watermarkManager.currentGlobalRev(tenantId))
                .build();
    }

    public ExpandResponse expand(ExpandRequest req) {
        if (req == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "ExpandRequest must not be null");
        }
        String tenantId = req.getTenantId();
        AuthzCommandService.requireValidTenant(tenantId);
        ConsistencyLevel level = req.getConsistency() == null ? ConsistencyLevel.MINIMIZE_LATENCY : req.getConsistency();
        if (level == ConsistencyLevel.AT_LEAST_AS_FRESH && req.getZookie() != null && !req.getZookie().isBlank()) {
            verifyZookieAndBounds(tenantId, req.getZookie());
        }
        AuthzModel model = modelCache.requireActiveModel(tenantId);
        ObjectRef obj = ObjectRef.of(req.getObjectType(), req.getObjectId());
        EvalOptions options = new EvalOptions(
                properties.getMaxDepth(), properties.getMaxNodesVisited(),
                properties.getMaxTuplesScanned(), false);
        EvalTreeNode root = expandEvaluator.expand(tenantId, model.schema(), obj, req.getRelation(), options);
        return ExpandResponse.builder()
                .root(toDtoNode(root))
                .resolvedRevision(watermarkManager.currentGlobalRev(tenantId))
                .build();
    }

    private boolean shouldBypassCache(String tenantId, ConsistencyLevel level, String zookieToken,
                                      String objectType, String objectId) {
        if (level == ConsistencyLevel.FULLY_CONSISTENT) {
            return true;
        }
        if (level == ConsistencyLevel.AT_LEAST_AS_FRESH && zookieToken != null && !zookieToken.isBlank()) {
            long requiredRev = verifyZookieAndBounds(tenantId, zookieToken);
            AuthzWatermarkManager.WatermarkSnapshot snap = watermarkManager.snapshot(tenantId, objectType, objectId);
            if (snap.effectiveObjRev() >= requiredRev || snap.globalRev() >= requiredRev) {
                return false;
            }
            long refreshed = watermarkManager.refreshGlobalRevFromRedis(tenantId);
            if (refreshed >= requiredRev) {
                return false;
            }
            // Legitimate write not yet visible in Redis/local cache — bypass cache and hit primary DB.
            return true;
        }
        return false;
    }

    private long verifyZookieAndBounds(String tenantId, String token) {
        final long reqRev;
        try {
            reqRev = ZookieSigner.verifyAndDecode(properties.getZookieSecret(), tenantId, token);
        } catch (BizException e) {
            metrics.recordZookieReject(e.getMessage() != null && e.getMessage().contains("tenant")
                    ? "tenant_mismatch" : "bad_sig");
            throw e;
        }
        long currentGlobal = watermarkManager.currentGlobalRev(tenantId);
        if (reqRev > currentGlobal) {
            long redisGlobal = watermarkManager.refreshGlobalRevFromRedis(tenantId);
            if (reqRev > redisGlobal) {
                long dbGlobal = watermarkManager.queryDbGlobalRev(tenantId);
                if (reqRev > dbGlobal) {
                    metrics.recordZookieReject("ahead_of_db");
                    throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(),
                            "Zookie revision exceeds tenant committed revision");
                }
            }
        }
        return reqRev;
    }

    private static SubjectRef buildSubject(String type, String id, String rel) {
        String normalizedRel = rel == null ? "" : rel.trim();
        return new SubjectRef(type, id, normalizedRel);
    }

    private static UsersetTreeNode toDtoNode(EvalTreeNode node) {
        return UsersetTreeNode.builder()
                .nodeType(node.nodeType())
                .objectRef(node.objectRef())
                .relation(node.relation())
                .subjects(node.subjects())
                .children(node.children().stream().map(AuthzQueryService::toDtoNode).toList())
                .build();
    }
}
