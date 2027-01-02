package vip.mate.agent.infrastructure.authz;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.infrastructure.dao.po.AuthzOutboxPO;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.agent.types.enums.ProjectMemberType;
import vip.mate.agent.types.enums.ProjectRole;
import vip.mate.api.authz.dto.BatchCheckItem;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.RelationTuple;
import vip.mate.base.authz.SubjectRef;
import vip.mate.starter.rebac.context.RebacPrincipal;
import vip.mate.starter.rebac.context.RebacSubjectResolver;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static vip.mate.agent.infrastructure.authz.AgentRebacModelConstants.*;

/**
 * Unified ReBAC authorization & tuple-sync facade for {@code mate-agent} (RFC-065 Phase 2).
 *
 * <ul>
 *   <li>Active whenever a {@link RebacTemplate} bean is present ({@code mate.rebac.enabled=true}).</li>
 *   <li>Grant / create writes go through Outbox + post-commit fast path with compensation replay.</li>
 *   <li>Revoke / delete operations are strictly <b>Revoke-First</b> (synchronous BEFORE local DB delete,
 *       fail-closed on RPC errors so a failed revoke aborts the transaction).</li>
 * </ul>
 */
@Slf4j
@Component
public class AgentRebacGuard {

    private final RebacTemplate rebacTemplate;
    private final RebacSubjectResolver subjectResolver;
    private final AgentRebacOutboxService outboxService;

    @Autowired
    public AgentRebacGuard(ObjectProvider<RebacTemplate> rebacTemplateProvider,
                           ObjectProvider<RebacSubjectResolver> subjectResolverProvider,
                           ObjectProvider<AgentRebacOutboxService> outboxServiceProvider) {
        this(rebacTemplateProvider == null ? null : rebacTemplateProvider.getIfAvailable(),
                subjectResolverProvider == null ? null : subjectResolverProvider.getIfAvailable(),
                outboxServiceProvider == null ? null : outboxServiceProvider.getIfAvailable());
    }

    public AgentRebacGuard(RebacTemplate rebacTemplate,
                           RebacSubjectResolver subjectResolver,
                           AgentRebacOutboxService outboxService) {
        this.rebacTemplate = rebacTemplate;
        this.subjectResolver = subjectResolver;
        this.outboxService = outboxService;
    }

    public boolean isRebacActive() {
        return rebacTemplate != null && subjectResolver != null;
    }

    // =========================================================================
    // Project Authorization & Sync
    // =========================================================================

    public void requireProjectRead(AgentProjectAggregate project) {
        require(ObjectRef.of(TYPE_PROJECT, project.getId()), REL_CAN_READ, project.getTenantId());
    }

    public void requireProjectWrite(AgentProjectAggregate project) {
        require(ObjectRef.of(TYPE_PROJECT, project.getId()), REL_CAN_WRITE, project.getTenantId());
    }

    public void requireProjectManage(AgentProjectAggregate project) {
        require(ObjectRef.of(TYPE_PROJECT, project.getId()), REL_CAN_MANAGE, project.getTenantId());
    }

    public ListObjectsResponse listReadableProjectIds() {
        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        String zookie = subjectResolver.resolveCurrentZookie();
        return rebacTemplate.listObjectIds(
                AgentAuthContext.resolveRebacTenantId(principal.tenantId()),
                TYPE_PROJECT, REL_CAN_READ, principal.subject(), null, zookie);
    }

    public List<AgentProjectAggregate> filterReadableProjectsByBatchCheck(List<AgentProjectAggregate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        String tenantId = AgentAuthContext.resolveRebacTenantId(principal.tenantId());
        String zookie = subjectResolver.resolveCurrentZookie();
        List<BatchCheckItem> items = new ArrayList<>(candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            items.add(BatchCheckItem.builder()
                    .key(Integer.toString(i))
                    .objectType(TYPE_PROJECT)
                    .objectId(candidates.get(i).getId())
                    .relation(REL_CAN_READ)
                    .subjectType(principal.subject().type())
                    .subjectId(principal.subject().id())
                    .subjectRelation(principal.subject().relation())
                    .build());
        }
        ConsistencyLevel level = (zookie == null || zookie.isBlank())
                ? ConsistencyLevel.MINIMIZE_LATENCY : ConsistencyLevel.AT_LEAST_AS_FRESH;
        BatchCheckResponse resp = rebacTemplate.batchCheck(tenantId, items, level, zookie);
        Map<String, Boolean> map = (resp == null || resp.getResults() == null) ? Map.of() : resp.getResults();
        List<AgentProjectAggregate> out = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            if (Boolean.TRUE.equals(map.get(Integer.toString(i)))) {
                out.add(candidates.get(i));
            }
        }
        return out;
    }

    public void syncProjectCreated(AgentProjectAggregate project, String ownerId, String workspaceId) {
        if (!isRebacActive()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(project.getTenantId());
        List<RelationTuple> writes = new ArrayList<>();
        if (ownerId != null && !ownerId.isBlank()) {
            writes.add(RelationTuple.of(
                    ObjectRef.of(TYPE_PROJECT, project.getId()),
                    REL_OWNER,
                    SubjectRef.of(TYPE_USER, ownerId.trim())));
        }
        if (workspaceId != null && !workspaceId.isBlank()) {
            writes.add(RelationTuple.of(
                    ObjectRef.of(TYPE_PROJECT, project.getId()),
                    REL_WORKSPACE,
                    SubjectRef.of(TYPE_WORKSPACE, workspaceId.trim())));
        }
        if (!writes.isEmpty()) {
            grantWithOutbox(tenantId, "project:" + project.getId() + ":create", writes, List.of(), ownerId);
        }
    }

    public void syncProjectMemberAdded(AgentProjectAggregate project, ProjectMemberEntity member) {
        if (!isRebacActive()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(project.getTenantId());
        RelationTuple tuple = toProjectMemberTuple(project.getId(), member);
        String bizKey = "project:" + project.getId() + ":member:" + member.getId() + ":" + member.getRole();
        grantWithOutbox(tenantId, bizKey, List.of(tuple), List.of(), AgentAuthContext.currentUserId());
    }

    /** Revoke-First: executes synchronously BEFORE local DB delete (RFC-065 P2-2). */
    public void revokeProjectMemberBeforeCommit(AgentProjectAggregate project, ProjectMemberEntity member) {
        if (!isRebacActive()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(project.getTenantId());
        RelationTuple tuple = toProjectMemberTuple(project.getId(), member);
        rebacTemplate.revoke(tenantId, tuple, AgentAuthContext.currentUserId());
    }

    /** Revoke-First: removes all project member/workspace tuples BEFORE deleting the project row. */
    public void revokeProjectAllBeforeDelete(AgentProjectAggregate project, List<ProjectMemberEntity> members) {
        if (!isRebacActive()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(project.getTenantId());
        List<RelationTuple> deletes = new ArrayList<>();
        if (members != null) {
            for (ProjectMemberEntity m : members) {
                deletes.add(toProjectMemberTuple(project.getId(), m));
            }
        }
        if (!deletes.isEmpty()) {
            rebacTemplate.writeTuples(tenantId, List.of(), deletes, AgentAuthContext.currentUserId(), null);
        }
    }

    public static RelationTuple toProjectMemberTuple(String projectId, ProjectMemberEntity member) {
        String subType = member.getMemberType() == ProjectMemberType.AGENT ? TYPE_AGENT : TYPE_USER;
        String rel = mapProjectRole(member.getRole());
        return RelationTuple.of(
                ObjectRef.of(TYPE_PROJECT, projectId),
                rel,
                SubjectRef.of(subType, member.getMemberRef().trim()));
    }

    private static String mapProjectRole(ProjectRole role) {
        if (role == null) {
            return REL_VIEWER;
        }
        return switch (role) {
            case OWNER -> REL_OWNER;
            case MAINTAINER -> REL_MAINTAINER;
            case VIEWER -> REL_VIEWER;
        };
    }

    // =========================================================================
    // Connector Authorization & Sync
    // =========================================================================

    public void requireConnectorUse(ConnectorInstanceAggregate connector) {
        require(ObjectRef.of(TYPE_CONNECTOR, connector.getId()), REL_CAN_USE, connector.getTenantId());
    }

    public void requireConnectorEdit(ConnectorInstanceAggregate connector) {
        require(ObjectRef.of(TYPE_CONNECTOR, connector.getId()), REL_CAN_EDIT, connector.getTenantId());
    }

    public ListObjectsResponse listUsableConnectorIds() {
        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        String zookie = subjectResolver.resolveCurrentZookie();
        return rebacTemplate.listObjectIds(
                AgentAuthContext.resolveRebacTenantId(principal.tenantId()),
                TYPE_CONNECTOR, REL_CAN_USE, principal.subject(), null, zookie);
    }

    public List<ConnectorInstanceAggregate> filterUsableConnectorsByBatchCheck(List<ConnectorInstanceAggregate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        String tenantId = AgentAuthContext.resolveRebacTenantId(principal.tenantId());
        String zookie = subjectResolver.resolveCurrentZookie();
        List<BatchCheckItem> items = new ArrayList<>(candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            items.add(BatchCheckItem.builder()
                    .key(Integer.toString(i))
                    .objectType(TYPE_CONNECTOR)
                    .objectId(candidates.get(i).getId())
                    .relation(REL_CAN_USE)
                    .subjectType(principal.subject().type())
                    .subjectId(principal.subject().id())
                    .subjectRelation(principal.subject().relation())
                    .build());
        }
        ConsistencyLevel level = (zookie == null || zookie.isBlank())
                ? ConsistencyLevel.MINIMIZE_LATENCY : ConsistencyLevel.AT_LEAST_AS_FRESH;
        BatchCheckResponse resp = rebacTemplate.batchCheck(tenantId, items, level, zookie);
        Map<String, Boolean> map = (resp == null || resp.getResults() == null) ? Map.of() : resp.getResults();
        List<ConnectorInstanceAggregate> out = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            if (Boolean.TRUE.equals(map.get(Integer.toString(i)))) {
                out.add(candidates.get(i));
            }
        }
        return out;
    }

    public void syncConnectorCreated(ConnectorInstanceAggregate connector, Collection<String> groupIds) {
        if (!isRebacActive()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(connector.getTenantId());
        List<RelationTuple> writes = new ArrayList<>();
        if (connector.getOwnerUserId() != null && !connector.getOwnerUserId().isBlank()
                && !"0".equals(connector.getOwnerUserId())) {
            writes.add(RelationTuple.of(
                    ObjectRef.of(TYPE_CONNECTOR, connector.getId()),
                    REL_OWNER,
                    SubjectRef.of(TYPE_USER, connector.getOwnerUserId().trim())));
        }
        writes.addAll(buildConnectorShareTuples(connector.getId(), connector.getVisibility(), groupIds));
        if (!writes.isEmpty()) {
            grantWithOutbox(tenantId, "connector:" + connector.getId() + ":create",
                    writes, List.of(), connector.getOwnerUserId());
        }
    }

    public void syncConnectorVisibilityChanged(ConnectorInstanceAggregate connector,
                                               ConnectorVisibility oldVisibility,
                                               Collection<String> oldGroupIds,
                                               ConnectorVisibility newVisibility,
                                               Collection<String> newGroupIds) {
        if (!isRebacActive()) {
            return;
        }
        Set<RelationTuple> oldSet = new LinkedHashSet<>(
                buildConnectorShareTuples(connector.getId(), oldVisibility, oldGroupIds));
        Set<RelationTuple> newSet = new LinkedHashSet<>(
                buildConnectorShareTuples(connector.getId(), newVisibility, newGroupIds));

        List<RelationTuple> writes = new ArrayList<>();
        for (RelationTuple t : newSet) {
            if (!oldSet.contains(t)) {
                writes.add(t);
            }
        }
        List<RelationTuple> deletes = new ArrayList<>();
        for (RelationTuple t : oldSet) {
            if (!newSet.contains(t)) {
                deletes.add(t);
            }
        }
        if (writes.isEmpty() && deletes.isEmpty()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(connector.getTenantId());
        if (!deletes.isEmpty()) {
            // Revoke-First when tightening visibility / removing shared groups.
            rebacTemplate.writeTuples(tenantId, writes, deletes, AgentAuthContext.currentUserId(), null);
        } else {
            grantWithOutbox(tenantId,
                    "connector:" + connector.getId() + ":share:" + UUID.randomUUID().toString().substring(0, 8),
                    writes, List.of(), AgentAuthContext.currentUserId());
        }
    }

    /** Revoke-First: executes synchronously BEFORE deleting the connector record. */
    public void revokeConnectorBeforeDelete(ConnectorInstanceAggregate connector, Collection<String> groupIds) {
        if (!isRebacActive()) {
            return;
        }
        String tenantId = AgentAuthContext.resolveRebacTenantId(connector.getTenantId());
        List<RelationTuple> deletes = new ArrayList<>();
        if (connector.getOwnerUserId() != null && !connector.getOwnerUserId().isBlank()
                && !"0".equals(connector.getOwnerUserId())) {
            deletes.add(RelationTuple.of(
                    ObjectRef.of(TYPE_CONNECTOR, connector.getId()),
                    REL_OWNER,
                    SubjectRef.of(TYPE_USER, connector.getOwnerUserId().trim())));
        }
        deletes.addAll(buildConnectorShareTuples(connector.getId(), connector.getVisibility(), groupIds));
        if (!deletes.isEmpty()) {
            rebacTemplate.writeTuples(tenantId, List.of(), deletes, AgentAuthContext.currentUserId(), null);
        }
    }

    static List<RelationTuple> buildConnectorShareTuples(String connectorId,
                                                         ConnectorVisibility visibility,
                                                         Collection<String> groupIds) {
        if (visibility == null || visibility == ConnectorVisibility.OWNER) {
            return List.of();
        }
        ObjectRef obj = ObjectRef.of(TYPE_CONNECTOR, connectorId);
        if (visibility == ConnectorVisibility.ALL) {
            return List.of(RelationTuple.of(obj, REL_SHARED_WITH, SubjectRef.wildcard(TYPE_USER)));
        }
        if (visibility == ConnectorVisibility.GROUPS && groupIds != null && !groupIds.isEmpty()) {
            List<RelationTuple> out = new ArrayList<>();
            for (String g : groupIds) {
                if (g != null && !g.isBlank()) {
                    out.add(RelationTuple.of(obj, REL_SHARED_WITH,
                            SubjectRef.ofUserset(TYPE_GROUP, g.trim(), REL_MEMBER)));
                }
            }
            return out;
        }
        return List.of();
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void require(ObjectRef object, String relation, String resourceTenantId) {
        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        String tenantId = AgentAuthContext.resolveRebacTenantId(
                resourceTenantId != null && !resourceTenantId.isBlank() ? resourceTenantId : principal.tenantId());
        String zookie = subjectResolver.resolveCurrentZookie();
        ConsistencyLevel level = (zookie == null || zookie.isBlank())
                ? ConsistencyLevel.MINIMIZE_LATENCY : ConsistencyLevel.AT_LEAST_AS_FRESH;
        rebacTemplate.require(tenantId, object, relation, principal.subject(), level, zookie, null);
    }

    private void grantWithOutbox(String tenantId, String bizKey,
                                 List<RelationTuple> writes, List<RelationTuple> deletes,
                                 String operatorId) {
        WriteTuplesRequest req = WriteTuplesRequest.builder()
                .tenantId(tenantId)
                .writes(writes.stream().map(AgentRebacGuard::toDto).toList())
                .deletes(deletes.stream().map(AgentRebacGuard::toDto).toList())
                .operatorId(operatorId)
                .build();

        AuthzOutboxPO outbox = outboxService == null ? null : outboxService.recordPending(tenantId, bizKey, req);
        Runnable syncCall = () -> {
            try {
                rebacTemplate.writeTuples(tenantId, writes, deletes, operatorId, null);
                if (outbox != null) {
                    outboxService.markSent(outbox.getId());
                }
            } catch (Exception e) {
                log.warn("[rebac] Post-commit sync deferred to outbox (bizKey={}): {}", bizKey, e.getMessage());
                if (outbox != null) {
                    outboxService.recordFailure(outbox.getId(),
                            outbox.getRetryCount() == null ? 0 : outbox.getRetryCount(), e.getMessage());
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    syncCall.run();
                }
            });
        } else {
            syncCall.run();
        }
    }

    private static TupleDTO toDto(RelationTuple t) {
        return TupleDTO.builder()
                .objectType(t.object().type())
                .objectId(t.object().id())
                .relation(t.relation())
                .subjectType(t.subject().type())
                .subjectId(t.subject().id())
                .subjectRelation(t.subject().relation())
                .conditionName(t.conditionName())
                .conditionContext(t.conditionContext())
                .build();
    }
}
