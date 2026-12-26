package vip.mate.agent.domain.model.valobj;

public record KnowledgeSearchHit(
        String docId,
        String title,
        String category,
        double score,
        String snippet
) {
}
