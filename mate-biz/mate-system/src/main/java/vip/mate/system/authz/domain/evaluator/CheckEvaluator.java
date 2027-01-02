package vip.mate.system.authz.domain.evaluator;

import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.adapter.port.ConditionEvaluator;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.dsl.DirectTypeConstraint;
import vip.mate.system.authz.domain.dsl.RelationDefinition;
import vip.mate.system.authz.domain.dsl.RewriteExpr;
import vip.mate.system.authz.domain.model.CheckEvalResult;
import vip.mate.system.authz.domain.model.EvalOptions;
import vip.mate.system.authz.domain.model.StoredTuple;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Pure domain Zanzibar graph Check evaluator (RFC-065 §5.5).
 *
 * <p>Features:
 * <ul>
 *   <li>Cycle detection via per-path {@code visited} set</li>
 *   <li>Hard guards on {@code maxDepth} and {@code maxNodesVisited} ({@code SECB103})</li>
 *   <li>Batch {@code IN} lookup for TTU edges (avoids N+1 and ThreadLocal issues)</li>
 *   <li>Leopard-style closure shortcut for indirect userset constraints</li>
 *   <li>{@code validUntil} propagation for time-bound conditions ({@code not_expired})</li>
 *   <li>Optional request-scoped memoization for {@code BatchCheck} / {@code ListObjects}</li>
 * </ul>
 */
public class CheckEvaluator {

    private final TupleQueryPort tupleQueryPort;
    private final ConditionEvaluator conditionEvaluator;

    public CheckEvaluator(TupleQueryPort tupleQueryPort, ConditionEvaluator conditionEvaluator) {
        this.tupleQueryPort = tupleQueryPort;
        this.conditionEvaluator = conditionEvaluator;
    }

    public CheckEvalResult evaluate(String tenantId,
                                    AuthzSchema schema,
                                    ObjectRef object,
                                    String relation,
                                    SubjectRef subject,
                                    Map<String, Object> runtimeContext,
                                    Instant serverNow,
                                    EvalOptions options) {
        Session session = new Session(tenantId, schema, runtimeContext,
                serverNow == null ? Instant.now() : serverNow,
                options == null ? EvalOptions.defaults() : options,
                new HashMap<>(), new HashMap<>());
        return session.check(object, relation, subject, 0, new HashSet<>());
    }

    public Session newSession(String tenantId,
                              AuthzSchema schema,
                              Map<String, Object> runtimeContext,
                              Instant serverNow,
                              EvalOptions options) {
        return new Session(tenantId, schema, runtimeContext,
                serverNow == null ? Instant.now() : serverNow,
                options == null ? EvalOptions.defaults() : options,
                new HashMap<>(), new HashMap<>());
    }

    record SubResult(boolean allowed, Instant validUntil) {
        static final SubResult FALSE = new SubResult(false, null);
        static final SubResult TRUE = new SubResult(true, null);
    }

    public final class Session {
        private final String tenantId;
        private final AuthzSchema schema;
        private final Map<String, Object> runtimeContext;
        private final Instant serverNow;
        private final EvalOptions options;
        private final Map<String, SubResult> memo;
        private final Map<String, Set<String>> closureCache;
        private final List<String> trace = new ArrayList<>();
        private int nodesVisited = 0;
        private int maxDepthReached = 0;

        Session(String tenantId, AuthzSchema schema, Map<String, Object> runtimeContext,
                Instant serverNow, EvalOptions options,
                Map<String, SubResult> memo, Map<String, Set<String>> closureCache) {
            this.tenantId = tenantId;
            this.schema = schema;
            this.runtimeContext = runtimeContext == null ? Map.of() : runtimeContext;
            this.serverNow = serverNow;
            this.options = options;
            this.memo = memo;
            this.closureCache = closureCache;
        }

        public CheckEvalResult check(ObjectRef object, String relation, SubjectRef subject) {
            return check(object, relation, subject, 0, new HashSet<>());
        }

        CheckEvalResult check(ObjectRef object, String relation, SubjectRef subject,
                              int depth, Set<String> visited) {
            int beforeNodes = nodesVisited;
            SubResult res = evalRelation(object, relation, subject, depth, visited);
            return new CheckEvalResult(res.allowed(), res.validUntil(),
                    options.debugTrace() ? trace : List.of(),
                    maxDepthReached, nodesVisited - beforeNodes);
        }

        private SubResult evalRelation(ObjectRef object, String relation, SubjectRef subject,
                                       int depth, Set<String> visited) {
            if (depth > options.maxDepth()) {
                throw new BizException(AuthzErrorCode.EVAL_LIMIT_EXCEEDED.getCode(),
                        "Evaluation exceeded max depth " + options.maxDepth() + " at " + object + "#" + relation);
            }
            if (depth > maxDepthReached) {
                maxDepthReached = depth;
            }
            String visitKey = object.format() + "#" + relation;
            if (visited.contains(visitKey)) {
                trace("CYCLE " + visitKey);
                return SubResult.FALSE;
            }
            String memoKey = visitKey + "@" + subject.format();
            SubResult cached = memo.get(memoKey);
            if (cached != null && visited.isEmpty()) {
                return cached;
            }
            if (++nodesVisited > options.maxNodesVisited()) {
                throw new BizException(AuthzErrorCode.EVAL_LIMIT_EXCEEDED.getCode(),
                        "Evaluation exceeded max nodes visited " + options.maxNodesVisited());
            }
            RelationDefinition relDef = schema.relation(object.type(), relation);
            if (relDef == null) {
                trace("UNKNOWN_REL " + visitKey);
                return SubResult.FALSE;
            }
            visited.add(visitKey);
            try {
                SubResult res = evalExpr(object, relation, relDef.expr(), subject, depth, visited);
                // Only memoize top-level or cycle-free completed sub-evaluations.
                if (visited.size() == 1 || res.allowed()) {
                    memo.putIfAbsent(memoKey, res);
                }
                return res;
            } finally {
                visited.remove(visitKey);
            }
        }

        private SubResult evalExpr(ObjectRef object, String relation, RewriteExpr expr,
                                   SubjectRef subject, int depth, Set<String> visited) {
            return switch (expr) {
                case RewriteExpr.DirectExpr d -> evalDirect(object, relation, d.constraints(), subject, depth, visited);
                case RewriteExpr.ComputedUsersetExpr cu -> evalRelation(object, cu.relation(), subject, depth + 1, visited);
                case RewriteExpr.TupleToUsersetExpr ttu -> evalTtu(object, ttu, subject, depth, visited);
                case RewriteExpr.UnionExpr u -> evalUnion(object, relation, u.children(), subject, depth, visited);
                case RewriteExpr.IntersectionExpr i -> evalIntersection(object, relation, i.children(), subject, depth, visited);
                case RewriteExpr.ExclusionExpr e -> evalExclusion(object, relation, e, subject, depth, visited);
            };
        }

        private SubResult evalDirect(ObjectRef object, String relation, List<DirectTypeConstraint> constraints,
                                     SubjectRef subject, int depth, Set<String> visited) {
            // 1. Exact direct tuple match (if allowed by schema constraints)
            for (DirectTypeConstraint c : constraints) {
                if (!c.wildcard() && !c.isUserset()
                        && c.subjectType().equals(subject.type())
                        && !subject.isUserset()) {
                    Optional<StoredTuple> tupleOpt = tupleQueryPort.findDirectTuple(
                            tenantId, object.type(), object.id(), relation,
                            subject.type(), subject.id(), subject.relation());
                    if (tupleOpt.isPresent()) {
                        ConditionEvaluator.ConditionResult cr = checkCondition(tupleOpt.get(), c.conditionName());
                        if (cr.passed()) {
                            trace("DIRECT_HIT " + object + "#" + relation + "@" + subject);
                            return new SubResult(true, cr.validUntil());
                        }
                    }
                }
            }

            // 2. Direct wildcard match (e.g. user:*)
            if (!subject.isUserset() && !subject.isWildcard()) {
                for (DirectTypeConstraint c : constraints) {
                    if (c.wildcard() && c.subjectType().equals(subject.type())) {
                        Optional<StoredTuple> tupleOpt = tupleQueryPort.findDirectTuple(
                                tenantId, object.type(), object.id(), relation,
                                subject.type(), SubjectRef.WILDCARD_ID, "");
                        if (tupleOpt.isPresent()) {
                            ConditionEvaluator.ConditionResult cr = checkCondition(tupleOpt.get(), c.conditionName());
                            if (cr.passed()) {
                                trace("WILDCARD_HIT " + object + "#" + relation + "@" + subject.type() + ":*");
                                return new SubResult(true, cr.validUntil());
                            }
                        }
                    }
                }
            }

            // 3. Exact userset match when caller explicitly asks about a userset subject (e.g. dept:10#member)
            if (subject.isUserset()) {
                for (DirectTypeConstraint c : constraints) {
                    if (c.isUserset()
                            && c.subjectType().equals(subject.type())
                            && c.subjectRelation().equals(subject.relation())) {
                        Optional<StoredTuple> tupleOpt = tupleQueryPort.findDirectTuple(
                                tenantId, object.type(), object.id(), relation,
                                subject.type(), subject.id(), subject.relation());
                        if (tupleOpt.isPresent()) {
                            ConditionEvaluator.ConditionResult cr = checkCondition(tupleOpt.get(), c.conditionName());
                            if (cr.passed()) {
                                trace("USERSET_EXACT_HIT " + object + "#" + relation + "@" + subject);
                                return new SubResult(true, cr.validUntil());
                            }
                        }
                    }
                }
            }

            // 4. Indirect userset expansion (with Leopard closure shortcut)
            boolean hasUsersetConstraint = constraints.stream().anyMatch(DirectTypeConstraint::isUserset);
            if (!hasUsersetConstraint) {
                return SubResult.FALSE;
            }
            List<StoredTuple> assigned = tupleQueryPort.findByObjectAndRelation(
                    tenantId, object.type(), object.id(), relation);
            Set<String> closure = null;
            for (StoredTuple tuple : assigned) {
                if (!tuple.isUserset()) {
                    continue;
                }
                DirectTypeConstraint matchingConstraint = findMatchingUsersetConstraint(constraints, tuple);
                if (matchingConstraint == null) {
                    continue;
                }
                ConditionEvaluator.ConditionResult cr = checkCondition(tuple, matchingConstraint.conditionName());
                if (!cr.passed()) {
                    continue;
                }
                String usersetKey = tuple.formatSubject();
                if (closure == null) {
                    closure = getClosure(subject);
                }
                if (closure.contains(usersetKey)) {
                    trace("CLOSURE_HIT " + object + "#" + relation + " via " + usersetKey);
                    return new SubResult(true, cr.validUntil());
                }
                ObjectRef usersetObj = ObjectRef.of(tuple.subjectType(), tuple.subjectId());
                SubResult nested = evalRelation(usersetObj, tuple.subjectRelation(), subject, depth + 1, visited);
                if (nested.allowed()) {
                    Instant combined = earliest(cr.validUntil(), nested.validUntil());
                    trace("USERSET_HIT " + object + "#" + relation + " via " + usersetKey);
                    return new SubResult(true, combined);
                }
            }
            return SubResult.FALSE;
        }

        private SubResult evalTtu(ObjectRef object, RewriteExpr.TupleToUsersetExpr ttu,
                                  SubjectRef subject, int depth, Set<String> visited) {
            List<StoredTuple> parentTuples = tupleQueryPort.findByObjectAndRelation(
                    tenantId, object.type(), object.id(), ttu.tuplesetRelation());
            if (parentTuples.isEmpty()) {
                return SubResult.FALSE;
            }
            // Group target ids by type for batch direct lookup before recursing.
            Map<String, List<String>> targetsByType = new HashMap<>();
            for (StoredTuple t : parentTuples) {
                if (!t.isUserset() && !t.isWildcard()) {
                    targetsByType.computeIfAbsent(t.subjectType(), k -> new ArrayList<>()).add(t.subjectId());
                }
            }
            // Fast path: batch check direct subject assignment on target objects.
            if (!subject.isUserset()) {
                for (Map.Entry<String, List<String>> entry : targetsByType.entrySet()) {
                    List<StoredTuple> batch = tupleQueryPort.findByObjectsAndRelation(
                            tenantId, entry.getKey(), entry.getValue(), ttu.computedRelation());
                    for (StoredTuple candidate : batch) {
                        if (candidate.subjectType().equals(subject.type())
                                && candidate.subjectId().equals(subject.id())
                                && candidate.subjectRelation().isEmpty()) {
                            ConditionEvaluator.ConditionResult cr = checkCondition(candidate, candidate.conditionName());
                            if (cr.passed()) {
                                trace("TTU_BATCH_HIT " + object + "#" + ttu.tuplesetRelation()
                                        + "->" + candidate.objectType() + ":" + candidate.objectId()
                                        + "#" + ttu.computedRelation());
                                return new SubResult(true, cr.validUntil());
                            }
                        }
                    }
                }
            }
            // Full recursive path for nested computed/TTU/userset relations.
            for (StoredTuple t : parentTuples) {
                if (t.isUserset() || t.isWildcard()) {
                    continue;
                }
                ObjectRef targetObj = ObjectRef.of(t.subjectType(), t.subjectId());
                SubResult nested = evalRelation(targetObj, ttu.computedRelation(), subject, depth + 1, visited);
                if (nested.allowed()) {
                    trace("TTU_HIT " + object + "#" + ttu.tuplesetRelation()
                            + "->" + targetObj + "#" + ttu.computedRelation());
                    return nested;
                }
            }
            return SubResult.FALSE;
        }

        private SubResult evalUnion(ObjectRef object, String relation, List<RewriteExpr> children,
                                    SubjectRef subject, int depth, Set<String> visited) {
            for (RewriteExpr child : children) {
                SubResult r = evalExpr(object, relation, child, subject, depth, visited);
                if (r.allowed()) {
                    return r;
                }
            }
            return SubResult.FALSE;
        }

        private SubResult evalIntersection(ObjectRef object, String relation, List<RewriteExpr> children,
                                           SubjectRef subject, int depth, Set<String> visited) {
            Instant combinedUntil = null;
            for (RewriteExpr child : children) {
                SubResult r = evalExpr(object, relation, child, subject, depth, visited);
                if (!r.allowed()) {
                    return SubResult.FALSE;
                }
                combinedUntil = earliest(combinedUntil, r.validUntil());
            }
            return new SubResult(true, combinedUntil);
        }

        private SubResult evalExclusion(ObjectRef object, String relation, RewriteExpr.ExclusionExpr e,
                                        SubjectRef subject, int depth, Set<String> visited) {
            SubResult base = evalExpr(object, relation, e.base(), subject, depth, visited);
            if (!base.allowed()) {
                return SubResult.FALSE;
            }
            SubResult subtracted = evalExpr(object, relation, e.subtract(), subject, depth, visited);
            if (subtracted.allowed()) {
                trace("EXCLUDED " + object + "#" + relation + "@" + subject);
                return new SubResult(false, earliest(base.validUntil(), subtracted.validUntil()));
            }
            return new SubResult(true, earliest(base.validUntil(), subtracted.validUntil()));
        }

        private DirectTypeConstraint findMatchingUsersetConstraint(List<DirectTypeConstraint> constraints,
                                                                   StoredTuple tuple) {
            for (DirectTypeConstraint c : constraints) {
                if (c.isUserset()
                        && c.subjectType().equals(tuple.subjectType())
                        && c.subjectRelation().equals(tuple.subjectRelation())) {
                    return c;
                }
            }
            return null;
        }

        private ConditionEvaluator.ConditionResult checkCondition(StoredTuple tuple, String schemaCondition) {
            String conditionName = tuple.conditionName() != null ? tuple.conditionName() : schemaCondition;
            if (conditionName == null || conditionName.isBlank()) {
                return ConditionEvaluator.ConditionResult.pass();
            }
            return conditionEvaluator.evaluate(conditionName, tuple.conditionContext(), runtimeContext, serverNow);
        }

        private Set<String> getClosure(SubjectRef subject) {
            return closureCache.computeIfAbsent(subject.format(),
                    k -> tupleQueryPort.findSubjectClosure(tenantId, subject));
        }

        private void trace(String msg) {
            if (options.debugTrace()) {
                trace.add(msg);
            }
        }
    }

    private static Instant earliest(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.isBefore(b) ? a : b;
    }
}
