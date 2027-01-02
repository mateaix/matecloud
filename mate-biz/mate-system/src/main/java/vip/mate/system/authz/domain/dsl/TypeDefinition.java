package vip.mate.system.authz.domain.dsl;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public record TypeDefinition(String name, Map<String, RelationDefinition> relations) {
    public TypeDefinition {
        Objects.requireNonNull(name, "type name must not be null");
        relations = relations == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(relations));
    }

    public RelationDefinition relation(String relationName) {
        return relations.get(relationName);
    }

    public boolean hasRelation(String relationName) {
        return relations.containsKey(relationName);
    }
}
