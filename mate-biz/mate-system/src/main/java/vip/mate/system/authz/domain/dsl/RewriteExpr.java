package vip.mate.system.authz.domain.dsl;

import java.util.List;

/**
 * Pure immutable AST for Zanzibar userset rewrite expressions (RFC-065 §5.3).
 */
public sealed interface RewriteExpr permits
        RewriteExpr.DirectExpr,
        RewriteExpr.ComputedUsersetExpr,
        RewriteExpr.TupleToUsersetExpr,
        RewriteExpr.UnionExpr,
        RewriteExpr.IntersectionExpr,
        RewriteExpr.ExclusionExpr {

    record DirectExpr(List<DirectTypeConstraint> constraints) implements RewriteExpr {
        public DirectExpr {
            constraints = List.copyOf(constraints);
        }
    }

    record ComputedUsersetExpr(String relation) implements RewriteExpr {
    }

    /**
     * Represents {@code computedRelation from tuplesetRelation}.
     */
    record TupleToUsersetExpr(String tuplesetRelation, String computedRelation) implements RewriteExpr {
    }

    record UnionExpr(List<RewriteExpr> children) implements RewriteExpr {
        public UnionExpr {
            children = List.copyOf(children);
        }
    }

    record IntersectionExpr(List<RewriteExpr> children) implements RewriteExpr {
        public IntersectionExpr {
            children = List.copyOf(children);
        }
    }

    record ExclusionExpr(RewriteExpr base, RewriteExpr subtract) implements RewriteExpr {
    }
}
