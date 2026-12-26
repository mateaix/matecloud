package vip.mate.agent.domain.model.valobj;

public record SloEvaluationResult(
        boolean breached,
        String reason
) {
}
