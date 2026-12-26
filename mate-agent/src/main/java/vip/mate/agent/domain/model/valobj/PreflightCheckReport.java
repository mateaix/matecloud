package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record PreflightCheckReport(
        String service,
        String targetVersion,
        boolean passed,
        List<PreflightCheckItem> checks
) {
}
