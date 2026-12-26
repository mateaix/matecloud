package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.MemoryTier;

public record MemoryRecallHit(
        String memoryId,
        String agentCode,
        MemoryTier tier,
        String title,
        double score,
        String content,
        boolean pinned
) {
}
