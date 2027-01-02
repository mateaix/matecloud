package vip.mate.system.authz.domain.dsl;

import java.util.Objects;

public record RelationDefinition(String name, RewriteExpr expr) {
    public RelationDefinition {
        Objects.requireNonNull(name, "relation name must not be null");
        Objects.requireNonNull(expr, "relation expr must not be null");
    }
}
