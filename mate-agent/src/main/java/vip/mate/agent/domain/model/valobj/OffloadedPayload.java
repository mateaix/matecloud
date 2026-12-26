package vip.mate.agent.domain.model.valobj;

public record OffloadedPayload(
        String contentSummary,
        String artifactJson,
        boolean offloaded
) {
}
