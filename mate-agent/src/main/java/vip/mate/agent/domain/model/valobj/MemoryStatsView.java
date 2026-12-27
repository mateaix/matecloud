package vip.mate.agent.domain.model.valobj;

public record MemoryStatsView(
        int total,
        int pinnedCount,
        int episodicCount,
        int semanticCount,
        int proceduralCount,
        int totalRecalls,
        int duplicateCandidateCount
) {
}
