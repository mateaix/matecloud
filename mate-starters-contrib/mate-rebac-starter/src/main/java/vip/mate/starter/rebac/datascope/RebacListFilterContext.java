package vip.mate.starter.rebac.datascope;

import java.util.List;

public record RebacListFilterContext(
        String idColumn,
        String[] includeTables,
        List<String> allowedObjectIds,
        boolean truncated
) {
}
