package vip.mate.system.authz.domain.dsl;

import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.system.authz.domain.adapter.port.ConditionEvaluator;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Static validator for compiled {@link AuthzSchema} instances (RFC-065 §5.4.1).
 */
public final class DslValidator {

    public static final int MAX_EXPR_DEPTH = 8;
    public static final int MAX_RELATIONS_PER_TYPE = 64;

    private final ConditionEvaluator conditionEvaluator;

    public DslValidator(ConditionEvaluator conditionEvaluator) {
        this.conditionEvaluator = conditionEvaluator;
    }

    public void validate(AuthzSchema schema) {
        if (schema == null || schema.types().isEmpty()) {
            throw error("Schema must contain at least one type");
        }
        for (TypeDefinition td : schema.types().values()) {
            if (td.relations().size() > MAX_RELATIONS_PER_TYPE) {
                throw error("Type '" + td.name() + "' exceeds max relations limit (" + MAX_RELATIONS_PER_TYPE + ")");
            }
            for (RelationDefinition rd : td.relations().values()) {
                validateExpr(schema, td, rd, rd.expr(), 1);
                detectZeroHopCycle(td, rd);
            }
        }
    }

    private void validateExpr(AuthzSchema schema, TypeDefinition td, RelationDefinition rd,
                              RewriteExpr expr, int depth) {
        if (depth > MAX_EXPR_DEPTH) {
            throw error("Relation '" + td.name() + "#" + rd.name()
                    + "' exceeds max expression nesting depth (" + MAX_EXPR_DEPTH + ")");
        }
        switch (expr) {
            case RewriteExpr.DirectExpr d -> {
                for (DirectTypeConstraint c : d.constraints()) {
                    TypeDefinition subjectType = schema.type(c.subjectType());
                    if (subjectType == null) {
                        throw error("Unknown subject type '" + c.subjectType()
                                + "' in '" + td.name() + "#" + rd.name() + "'");
                    }
                    if (c.isUserset() && !subjectType.hasRelation(c.subjectRelation())) {
                        throw error("Unknown userset relation '" + c.subjectType() + "#" + c.subjectRelation()
                                + "' referenced in '" + td.name() + "#" + rd.name() + "'");
                    }
                    if (c.conditionName() != null && !conditionEvaluator.isSupported(c.conditionName())) {
                        throw error("Unsupported condition '" + c.conditionName()
                                + "' in '" + td.name() + "#" + rd.name() + "'");
                    }
                }
            }
            case RewriteExpr.ComputedUsersetExpr cu -> {
                if (!td.hasRelation(cu.relation())) {
                    throw error("Unknown computed relation '" + cu.relation()
                            + "' in type '" + td.name() + "'");
                }
            }
            case RewriteExpr.TupleToUsersetExpr ttu -> {
                RelationDefinition tuplesetDef = td.relation(ttu.tuplesetRelation());
                if (tuplesetDef == null) {
                    throw error("Unknown tupleset relation '" + ttu.tuplesetRelation()
                            + "' in '" + td.name() + "#" + rd.name() + "'");
                }
                List<DirectTypeConstraint> directTargets = collectDirectConstraints(tuplesetDef.expr());
                if (directTargets.isEmpty()) {
                    throw error("Tupleset relation '" + td.name() + "#" + ttu.tuplesetRelation()
                            + "' must contain at least one direct type constraint");
                }
                for (DirectTypeConstraint c : directTargets) {
                    if (c.wildcard() || c.isUserset()) {
                        throw error("Tupleset relation '" + td.name() + "#" + ttu.tuplesetRelation()
                                + "' cannot use wildcard or userset target '" + c.format() + "'");
                    }
                    TypeDefinition targetType = schema.type(c.subjectType());
                    if (targetType == null || !targetType.hasRelation(ttu.computedRelation())) {
                        throw error("Target type '" + c.subjectType() + "' of tupleset '" + ttu.tuplesetRelation()
                                + "' does not define relation '" + ttu.computedRelation() + "'");
                    }
                }
            }
            case RewriteExpr.UnionExpr u -> u.children().forEach(ch ->
                    validateExpr(schema, td, rd, ch, depth + 1));
            case RewriteExpr.IntersectionExpr i -> i.children().forEach(ch ->
                    validateExpr(schema, td, rd, ch, depth + 1));
            case RewriteExpr.ExclusionExpr e -> {
                validateExpr(schema, td, rd, e.base(), depth + 1);
                validateExpr(schema, td, rd, e.subtract(), depth + 1);
            }
        }
    }

    /**
     * Detects zero-hop computed-userset cycles within a single type (e.g. {@code define a: a} or
     * {@code define a: b; define b: a}).
     */
    private void detectZeroHopCycle(TypeDefinition td, RelationDefinition start) {
        Set<String> visiting = new HashSet<>();
        Set<String> visited = new HashSet<>();
        dfsComputed(td, start.name(), visiting, visited);
    }

    private void dfsComputed(TypeDefinition td, String relName, Set<String> visiting, Set<String> visited) {
        if (visited.contains(relName)) {
            return;
        }
        if (!visiting.add(relName)) {
            throw error("Zero-hop cyclic relation reference detected involving '"
                    + td.name() + "#" + relName + "'");
        }
        RelationDefinition rd = td.relation(relName);
        if (rd != null) {
            Deque<RewriteExpr> stack = new ArrayDeque<>();
            stack.push(rd.expr());
            while (!stack.isEmpty()) {
                RewriteExpr cur = stack.pop();
                switch (cur) {
                    case RewriteExpr.ComputedUsersetExpr cu -> dfsComputed(td, cu.relation(), visiting, visited);
                    case RewriteExpr.UnionExpr u -> u.children().forEach(stack::push);
                    case RewriteExpr.IntersectionExpr i -> i.children().forEach(stack::push);
                    case RewriteExpr.ExclusionExpr e -> {
                        stack.push(e.base());
                        stack.push(e.subtract());
                    }
                    case RewriteExpr.DirectExpr ignored -> {
                    }
                    case RewriteExpr.TupleToUsersetExpr ignored -> {
                    }
                }
            }
        }
        visiting.remove(relName);
        visited.add(relName);
    }

    public static List<DirectTypeConstraint> collectDirectConstraints(RewriteExpr expr) {
        List<DirectTypeConstraint> out = new ArrayList<>();
        collectDirect(expr, out);
        return out;
    }

    private static void collectDirect(RewriteExpr expr, List<DirectTypeConstraint> out) {
        switch (expr) {
            case RewriteExpr.DirectExpr d -> out.addAll(d.constraints());
            case RewriteExpr.UnionExpr u -> u.children().forEach(ch -> collectDirect(ch, out));
            case RewriteExpr.IntersectionExpr i -> i.children().forEach(ch -> collectDirect(ch, out));
            case RewriteExpr.ExclusionExpr e -> collectDirect(e.base(), out);
            case RewriteExpr.ComputedUsersetExpr ignored -> {
            }
            case RewriteExpr.TupleToUsersetExpr ignored -> {
            }
        }
    }

    private static BizException error(String message) {
        return new BizException(AuthzErrorCode.INVALID_DSL.getCode(), message);
    }
}
