package vip.mate.agent.domain.model.valobj;

public record PreflightCheckItem(
        String name,
        boolean passed,
        String detail
) {
}
