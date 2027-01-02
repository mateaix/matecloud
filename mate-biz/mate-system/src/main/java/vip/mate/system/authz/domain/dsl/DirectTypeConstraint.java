package vip.mate.system.authz.domain.dsl;

import java.util.Objects;

/**
 * Direct assignment type constraint inside {@code [...]} brackets.
 * Examples: {@code user}, {@code dept#member}, {@code user:* with not_expired}.
 */
public record DirectTypeConstraint(
        String subjectType,
        String subjectRelation,
        boolean wildcard,
        String conditionName
) {
    public DirectTypeConstraint {
        Objects.requireNonNull(subjectType, "subjectType must not be null");
        subjectRelation = subjectRelation == null ? "" : subjectRelation;
        conditionName = (conditionName == null || conditionName.isBlank()) ? null : conditionName;
    }

    public boolean isUserset() {
        return !subjectRelation.isEmpty();
    }

    public String format() {
        String base = wildcard
                ? subjectType + ":*"
                : (subjectRelation.isEmpty() ? subjectType : subjectType + "#" + subjectRelation);
        return conditionName == null ? base : base + " with " + conditionName;
    }
}
