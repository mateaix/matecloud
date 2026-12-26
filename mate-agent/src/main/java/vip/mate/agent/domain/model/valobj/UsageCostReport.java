package vip.mate.agent.domain.model.valobj;

import java.math.BigDecimal;
import java.util.Map;

public record UsageCostReport(
        long totalTokens,
        BigDecimal totalCostUsd,
        Map<String, Long> tokensByAgent,
        Map<String, BigDecimal> costByModel,
        Map<String, Long> tokensByDate
) {
}
