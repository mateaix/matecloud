package vip.mate.system.authz.domain.model;

import java.util.List;

public record ListObjectsEvalResult(
        List<String> objectIds,
        boolean truncated,
        int tuplesScanned
) {
    public ListObjectsEvalResult {
        objectIds = objectIds == null ? List.of() : List.copyOf(objectIds);
    }
}
