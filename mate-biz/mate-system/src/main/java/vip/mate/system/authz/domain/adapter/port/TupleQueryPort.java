package vip.mate.system.authz.domain.adapter.port;

import vip.mate.base.authz.SubjectRef;
import vip.mate.system.authz.domain.model.StoredTuple;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Pure domain read port for relation tuples.
 * <p>Every method MUST receive an explicit {@code tenantId} (RFC-065 P0-4).
 */
public interface TupleQueryPort {

    Optional<StoredTuple> findDirectTuple(String tenantId,
                                          String objectType,
                                          String objectId,
                                          String relation,
                                          String subjectType,
                                          String subjectId,
                                          String subjectRelation);

    List<StoredTuple> findByObjectAndRelation(String tenantId,
                                              String objectType,
                                              String objectId,
                                              String relation);

    List<StoredTuple> findByObjectsAndRelation(String tenantId,
                                               String objectType,
                                               Collection<String> objectIds,
                                               String relation);

    List<StoredTuple> findBySubject(String tenantId,
                                    String subjectType,
                                    String subjectId,
                                    String subjectRelation,
                                    String objectTypeFilter,
                                    String relationFilter,
                                    int limit);

    /**
     * Lightweight Leopard-style closure of indirect userset memberships for {@code subject},
     * formatted as {@code "type:id#relation"} (e.g. {@code dept:10#member}).
     */
    Set<String> findSubjectClosure(String tenantId, SubjectRef subject);

    boolean existsByObjectType(String tenantId, String objectType);

    boolean existsByObjectTypeAndRelation(String tenantId, String objectType, String relation);
}
