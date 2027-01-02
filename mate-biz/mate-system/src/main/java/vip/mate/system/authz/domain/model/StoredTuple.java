package vip.mate.system.authz.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record StoredTuple(
        String objectType,
        String objectId,
        String relation,
        String subjectType,
        String subjectId,
        String subjectRelation,
        String conditionName,
        Map<String, Object> conditionContext,
        long createdRevision
) {
    public StoredTuple {
        subjectRelation = subjectRelation == null ? "" : subjectRelation;
        conditionName = (conditionName == null || conditionName.isBlank()) ? null : conditionName;
        conditionContext = (conditionContext == null || conditionContext.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(conditionContext));
    }

    public boolean isUserset() {
        return !subjectRelation.isEmpty();
    }

    public boolean isWildcard() {
        return "*".equals(subjectId);
    }

    public String formatSubject() {
        return subjectRelation.isEmpty()
                ? (subjectType + ":" + subjectId)
                : (subjectType + ":" + subjectId + "#" + subjectRelation);
    }
}
