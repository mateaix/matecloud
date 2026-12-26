package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record TerminalCommandAdvice(
        String rawCommand,
        boolean allowed,
        String riskLevel,
        String explanation,
        List<String> warnings,
        String suggestedFix
) {
}
