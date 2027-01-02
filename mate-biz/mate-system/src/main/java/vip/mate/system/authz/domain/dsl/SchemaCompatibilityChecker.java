package vip.mate.system.authz.domain.dsl;

import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks whether activating a new {@link AuthzSchema} removes types or relations
 * that still have persisted tuples (RFC-065 §5.4.2, error code {@code SECA104}).
 */
public final class SchemaCompatibilityChecker {

    public List<String> findConflicts(String tenantId,
                                      AuthzSchema currentActive,
                                      AuthzSchema candidate,
                                      TupleQueryPort tupleQueryPort) {
        if (currentActive == null) {
            return List.of();
        }
        List<String> conflicts = new ArrayList<>();
        for (TypeDefinition oldType : currentActive.types().values()) {
            TypeDefinition newType = candidate.type(oldType.name());
            if (newType == null) {
                if (tupleQueryPort.existsByObjectType(tenantId, oldType.name())) {
                    conflicts.add("type '" + oldType.name() + "' removed while tuples still exist");
                }
                continue;
            }
            for (RelationDefinition oldRel : oldType.relations().values()) {
                if (!newType.hasRelation(oldRel.name())) {
                    if (tupleQueryPort.existsByObjectTypeAndRelation(tenantId, oldType.name(), oldRel.name())) {
                        conflicts.add("relation '" + oldType.name() + "#" + oldRel.name()
                                + "' removed while tuples still exist");
                    }
                }
            }
        }
        return conflicts;
    }
}
