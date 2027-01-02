package vip.mate.system.authz.domain.dsl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable compiled namespace authorization schema.
 */
public record AuthzSchema(String version, Map<String, TypeDefinition> types) {
    public AuthzSchema {
        Objects.requireNonNull(version, "schema version must not be null");
        types = types == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(types));
    }

    public TypeDefinition type(String typeName) {
        return types.get(typeName);
    }

    public RelationDefinition relation(String typeName, String relationName) {
        TypeDefinition td = types.get(typeName);
        return td == null ? null : td.relation(relationName);
    }

    /**
     * Collects all direct relation references across the schema that can target {@code targetType}
     * (used by reverse graph traversal in {@code ListObjectsEvaluator}).
     */
    public List<IncomingEdgeSpec> findIncomingEdgesForType(String targetType) {
        List<IncomingEdgeSpec> edges = new ArrayList<>();
        for (TypeDefinition td : types.values()) {
            for (RelationDefinition rd : td.relations().values()) {
                collectDirectTargets(td.name(), rd.name(), rd.expr(), targetType, edges);
            }
        }
        return edges;
    }

    private static void collectDirectTargets(String objectType, String relation, RewriteExpr expr,
                                             String targetType, List<IncomingEdgeSpec> out) {
        switch (expr) {
            case RewriteExpr.DirectExpr d -> {
                for (DirectTypeConstraint c : d.constraints()) {
                    if (c.subjectType().equals(targetType)) {
                        out.add(new IncomingEdgeSpec(objectType, relation, c.subjectRelation()));
                    }
                }
            }
            case RewriteExpr.UnionExpr u -> u.children().forEach(ch ->
                    collectDirectTargets(objectType, relation, ch, targetType, out));
            case RewriteExpr.IntersectionExpr i -> i.children().forEach(ch ->
                    collectDirectTargets(objectType, relation, ch, targetType, out));
            case RewriteExpr.ExclusionExpr e -> {
                collectDirectTargets(objectType, relation, e.base(), targetType, out);
            }
            case RewriteExpr.ComputedUsersetExpr ignored -> {
            }
            case RewriteExpr.TupleToUsersetExpr ignored -> {
            }
        }
    }

    public record IncomingEdgeSpec(String objectType, String relation, String subjectRelation) {
    }
}
