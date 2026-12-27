package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentMemoryRepository;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.valobj.MemoryRecallHit;
import vip.mate.agent.domain.model.valobj.MemoryStatsView;
import vip.mate.agent.domain.service.MemoryMaintenanceDomainService;
import vip.mate.agent.domain.service.MemoryRetrievalDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AgentMemoryCommandService {

    private static final int MAX_IMPORT_BATCH = 100;

    private final IAgentMemoryRepository memoryRepository;
    private final MemoryRetrievalDomainService retrievalService;

    @Autowired(required = false)
    private MemoryMaintenanceDomainService maintenanceService;

    public record CreateMemoryCommand(String agentCode, String workspaceId, MemoryTier tier,
                                      String title, String content, String tags, Integer importance) {}
    public record UpdateMemoryCommand(MemoryTier tier, String title, String content, String tags, Integer importance) {}
    public record DedupResult(int scanned, int removed) {}
    public record PortableMemoryBundle(String agentCode, int count, List<CreateMemoryCommand> items) {}

    public List<AgentMemoryAggregate> list(String agentCode, MemoryTier tier) {
        return memoryRepository.findVisible(AgentAuthContext.currentTenantId(), agentCode, tier);
    }

    public MemoryStatsView stats(String agentCode) {
        List<AgentMemoryAggregate> items = memoryRepository.findVisible(
                AgentAuthContext.currentTenantId(), agentCode, null);
        return maintenance().computeStats(items);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentMemoryAggregate create(CreateMemoryCommand cmd) {
        AgentMemoryAggregate agg = AgentMemoryAggregate.create(
                SnowflakeUtil.newSnowflakeId(), AgentAuthContext.currentTenantId(),
                cmd.agentCode(), cmd.workspaceId(), cmd.tier(),
                cmd.title(), cmd.content(), cmd.tags(), cmd.importance());
        memoryRepository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentMemoryAggregate update(String id, UpdateMemoryCommand cmd) {
        AgentMemoryAggregate agg = mustOwn(id);
        agg.update(cmd.tier(), cmd.title(), cmd.content(), cmd.tags(), cmd.importance());
        memoryRepository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public List<MemoryRecallHit> recall(String agentCode, String query, int topK) {
        List<AgentMemoryAggregate> candidates = memoryRepository.findVisible(
                AgentAuthContext.currentTenantId(), agentCode, null);
        List<MemoryRecallHit> hits = retrievalService.recall(candidates, query, topK <= 0 ? 5 : topK);
        for (MemoryRecallHit hit : hits) {
            memoryRepository.findById(hit.memoryId()).ifPresent(m -> {
                m.recordRecall();
                memoryRepository.update(m);
            });
        }
        return hits;
    }

    @Transactional(rollbackFor = Exception.class)
    public DedupResult deduplicate(String agentCode) {
        List<AgentMemoryAggregate> items = memoryRepository.findVisible(
                AgentAuthContext.currentTenantId(), agentCode, null);
        List<AgentMemoryAggregate> removable = maintenance().findDuplicateMemoriesToRemove(items);
        String tenantId = AgentAuthContext.currentTenantId();
        int removed = 0;
        for (AgentMemoryAggregate dup : removable) {
            if (dup.getTenantId() != null && dup.getTenantId().equals(tenantId)) {
                memoryRepository.deleteById(dup.getId());
                removed++;
            }
        }
        return new DedupResult(items.size(), removed);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentMemoryAggregate pin(String id, boolean pinned) {
        AgentMemoryAggregate agg = mustOwn(id);
        agg.pin(pinned);
        memoryRepository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        mustOwn(id);
        memoryRepository.deleteById(id);
    }

    public PortableMemoryBundle exportBundle(String agentCode) {
        List<CreateMemoryCommand> items = memoryRepository
                .findVisible(AgentAuthContext.currentTenantId(), agentCode, null)
                .stream()
                .map(m -> new CreateMemoryCommand(m.getAgentCode(), m.getWorkspaceId(), m.getTier(),
                        m.getTitle(), m.getContent(), m.getTags(), m.getImportance()))
                .toList();
        return new PortableMemoryBundle(agentCode == null ? "*" : agentCode, items.size(), items);
    }

    @Transactional(rollbackFor = Exception.class)
    public int importBundle(String agentCode, List<CreateMemoryCommand> items) {
        if (items == null || items.isEmpty()) return 0;
        if (items.size() > MAX_IMPORT_BATCH) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Import batch exceeds limit of " + MAX_IMPORT_BATCH);
        }
        List<CreateMemoryCommand> safeItems = new ArrayList<>(items);
        int imported = 0;
        for (CreateMemoryCommand item : safeItems) {
            AgentMemoryAggregate agg = AgentMemoryAggregate.create(
                    SnowflakeUtil.newSnowflakeId(), AgentAuthContext.currentTenantId(),
                    agentCode == null || agentCode.isBlank() ? item.agentCode() : agentCode,
                    item.workspaceId(), item.tier(), item.title(), item.content(),
                    item.tags(), item.importance());
            memoryRepository.save(agg);
            imported++;
        }
        return imported;
    }

    private MemoryMaintenanceDomainService maintenance() {
        return maintenanceService != null ? maintenanceService : new MemoryMaintenanceDomainService();
    }

    private AgentMemoryAggregate mustOwn(String id) {
        AgentMemoryAggregate agg = memoryRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                        "Memory not found: " + id));
        String tenantId = AgentAuthContext.currentTenantId();
        if ("0".equals(agg.getTenantId()) && !"0".equals(tenantId)) {
            throw new BizException(AgentErrorCode.CANNOT_DELETE_BUILTIN.getCode(),
                    "Built-in memory cannot be modified by tenant");
        }
        if (agg.getTenantId() != null && !"0".equals(agg.getTenantId()) && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
