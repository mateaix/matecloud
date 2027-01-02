package vip.mate.system.authz.domain.evaluator;

import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.dsl.AuthzSchema;
import vip.mate.system.authz.domain.dsl.RelationDefinition;
import vip.mate.system.authz.domain.dsl.RewriteExpr;
import vip.mate.system.authz.domain.model.EvalOptions;
import vip.mate.system.authz.domain.model.EvalTreeNode;
import vip.mate.system.authz.domain.model.StoredTuple;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure domain Expand evaluator producing a structured {@link EvalTreeNode} tree
 * explaining why principals hold or lack a given relation.
 */
public class ExpandEvaluator {

    private final TupleQueryPort tupleQueryPort;

    public ExpandEvaluator(TupleQueryPort tupleQueryPort) {
        this.tupleQueryPort = tupleQueryPort;
    }

    public EvalTreeNode expand(String tenantId,
                               AuthzSchema schema,
                               ObjectRef object,
                               String relation,
                               EvalOptions options) {
        EvalOptions effective = options == null ? EvalOptions.defaults() : options;
        return expandRelation(tenantId, schema, object, relation, 0, effective, new HashSet<>());
    }

    private EvalTreeNode expandRelation(String tenantId, AuthzSchema schema, ObjectRef object,
                                        String relation, int depth, EvalOptions options, Set<String> visited) {
        if (depth > options.maxDepth()) {
            throw new BizException(AuthzErrorCode.EVAL_LIMIT_EXCEEDED.getCode(),
                    "Expand exceeded max depth " + options.maxDepth());
        }
        String key = object.format() + "#" + relation;
        if (!visited.add(key)) {
            return new EvalTreeNode("CYCLE", object.format(), relation, List.of(), List.of());
        }
        try {
            RelationDefinition rd = schema.relation(object.type(), relation);
            if (rd == null) {
                return new EvalTreeNode("UNKNOWN", object.format(), relation, List.of(), List.of());
            }
            return expandExpr(tenantId, schema, object, relation, rd.expr(), depth, options, visited);
        } finally {
            visited.remove(key);
        }
    }

    private EvalTreeNode expandExpr(String tenantId, AuthzSchema schema, ObjectRef object, String relation,
                                    RewriteExpr expr, int depth, EvalOptions options, Set<String> visited) {
        return switch (expr) {
            case RewriteExpr.DirectExpr ignored -> {
                List<StoredTuple> tuples = tupleQueryPort.findByObjectAndRelation(
                        tenantId, object.type(), object.id(), relation);
                List<String> subjects = new ArrayList<>();
                List<EvalTreeNode> children = new ArrayList<>();
                for (StoredTuple t : tuples) {
                    subjects.add(t.formatSubject());
                    if (t.isUserset()) {
                        children.add(expandRelation(tenantId, schema,
                                ObjectRef.of(t.subjectType(), t.subjectId()),
                                t.subjectRelation(), depth + 1, options, visited));
                    }
                }
                yield new EvalTreeNode("DIRECT", object.format(), relation, subjects, children);
            }
            case RewriteExpr.ComputedUsersetExpr cu ->
                    expandRelation(tenantId, schema, object, cu.relation(), depth + 1, options, visited);
            case RewriteExpr.TupleToUsersetExpr ttu -> {
                List<StoredTuple> parents = tupleQueryPort.findByObjectAndRelation(
                        tenantId, object.type(), object.id(), ttu.tuplesetRelation());
                List<EvalTreeNode> children = new ArrayList<>();
                for (StoredTuple p : parents) {
                    if (!p.isUserset() && !p.isWildcard()) {
                        children.add(expandRelation(tenantId, schema,
                                ObjectRef.of(p.subjectType(), p.subjectId()),
                                ttu.computedRelation(), depth + 1, options, visited));
                    }
                }
                yield new EvalTreeNode("TTU", object.format(), ttu.computedRelation() + " from " + ttu.tuplesetRelation(),
                        List.of(), children);
            }
            case RewriteExpr.UnionExpr u -> new EvalTreeNode("UNION", object.format(), relation, List.of(),
                    u.children().stream()
                            .map(ch -> expandExpr(tenantId, schema, object, relation, ch, depth, options, visited))
                            .toList());
            case RewriteExpr.IntersectionExpr i -> new EvalTreeNode("INTERSECTION", object.format(), relation, List.of(),
                    i.children().stream()
                            .map(ch -> expandExpr(tenantId, schema, object, relation, ch, depth, options, visited))
                            .toList());
            case RewriteExpr.ExclusionExpr e -> new EvalTreeNode("EXCLUSION", object.format(), relation, List.of(),
                    List.of(
                            expandExpr(tenantId, schema, object, relation, e.base(), depth, options, visited),
                            expandExpr(tenantId, schema, object, relation, e.subtract(), depth, options, visited)
                    ));
        };
    }
}
