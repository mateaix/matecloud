package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.valobj.MemoryRecallHit;
import vip.mate.agent.domain.service.MemoryRetrievalDomainService;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.base.exception.BizException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemoryRetrievalDomainServiceTest {

    @Test
    void ranksPinnedAndRelevantMemoriesHigherAndValidatesImportance() {
        MemoryRetrievalDomainService svc = new MemoryRetrievalDomainService();
        AgentMemoryAggregate m1 = AgentMemoryAggregate.create("m1", "0", "ops-sre", null,
                MemoryTier.PROCEDURAL, "灰度异常先回滚", "先恢复网关快照再排查", "rollback,灰度", 9);
        m1.pin(true);
        AgentMemoryAggregate m2 = AgentMemoryAggregate.create("m2", "0", "ops-sre", null,
                MemoryTier.EPISODIC, "昨天 CPU 尖峰", "批处理任务导致 CPU 升高", "cpu", 4);

        List<MemoryRecallHit> hits = svc.recall(List.of(m1, m2), "灰度回滚", 5);
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).memoryId()).isEqualTo("m1");
        assertThat(hits.get(0).pinned()).isTrue();

        assertThatThrownBy(() -> AgentMemoryAggregate.create("m3", "0", "ops-sre", null,
                MemoryTier.SEMANTIC, "bad", "bad", "", 11))
                .isInstanceOf(BizException.class);
    }
}
