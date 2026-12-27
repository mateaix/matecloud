package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.valobj.MemoryStatsView;
import vip.mate.agent.domain.service.MemoryMaintenanceDomainService;
import vip.mate.agent.types.enums.MemoryTier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MemoryMaintenanceDomainServiceTest {

    private final MemoryMaintenanceDomainService service = new MemoryMaintenanceDomainService();

    @Test
    void computesStatsAndSelectsBestSurvivorWhenDeduplicating() {
        AgentMemoryAggregate low = AgentMemoryAggregate.create(
                "m1", "t1", "ops-sre", null, MemoryTier.SEMANTIC, "Timeout Rule", "Check  gateway  timeout", "ops", 5);
        AgentMemoryAggregate highPinned = AgentMemoryAggregate.create(
                "m2", "t1", "ops-sre", null, MemoryTier.SEMANTIC, "timeout rule", "Check gateway timeout", "ops", 4);
        highPinned.pin(true);
        highPinned.recordRecall();
        AgentMemoryAggregate builtin = AgentMemoryAggregate.create(
                "m3", "0", "ops-sre", null, MemoryTier.PROCEDURAL, "Timeout Rule", "Check gateway timeout", "ops", 1);

        MemoryStatsView stats = service.computeStats(List.of(low, highPinned, builtin));
        assertThat(stats.total()).isEqualTo(3);
        assertThat(stats.pinnedCount()).isEqualTo(1);
        assertThat(stats.semanticCount()).isEqualTo(2);
        assertThat(stats.proceduralCount()).isEqualTo(1);
        assertThat(stats.totalRecalls()).isEqualTo(1);
        assertThat(stats.duplicateCandidateCount()).isEqualTo(2);

        List<AgentMemoryAggregate> removable = service.findDuplicateMemoriesToRemove(List.of(low, highPinned, builtin));
        assertThat(removable).extracting(AgentMemoryAggregate::getId).containsExactlyInAnyOrder("m1", "m2");
        // Built-in memory (tenantId=0) must never be marked removable.
        assertThat(removable).noneMatch(m -> "0".equals(m.getTenantId()));
    }
}
